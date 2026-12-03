// Получение цены, наличия и названия товара с Озона.
// Озон закрыт антибот-защитой и CORS, поэтому страницу открывает настоящий
// Chromium через Playwright с постоянным профилем (куки антибота сохраняются
// между запусками). Данные берутся из JSON-LD карточки товара, с запасными
// вариантами на случай, если разметка поменяется.

import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PROFILE_DIR = path.join(__dirname, '..', 'data', 'browser-profile');

export const OZON_BASE = process.env.OZON_BASE || 'https://am.ozon.com';
const CACHE_TTL_MS = Number(process.env.OZON_CACHE_MIN || 5) * 60_000;
const MAX_PARALLEL = 2;
const UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

const cache = new Map(); // key -> { at, data }
let ctxPromise = null;
let active = 0;
const waiters = [];

/** Превращает ввод пользователя (артикул, ссылка, короткая ссылка) в URL. */
export function normalizeInput(raw) {
  const input = String(raw || '').trim();
  if (!input) throw new Error('Пустой артикул');
  if (/^\d{4,15}$/.test(input)) {
    return { key: input, url: `${OZON_BASE}/product/${input}/` };
  }
  let url;
  try {
    url = new URL(input.startsWith('http') ? input : `https://${input}`);
  } catch {
    throw new Error('Это не похоже на артикул или ссылку Озона');
  }
  if (!/(^|\.)ozon\.(ru|com|kz|by)$/i.test(url.hostname) && !/ozon\./i.test(url.hostname)) {
    throw new Error('Ссылка должна вести на Озон');
  }
  const sku = skuFromUrl(url.href);
  if (sku) return { key: sku, url: `${OZON_BASE}/product/${sku}/` };
  // короткая ссылка вида /t/XXXX — откроем как есть, артикул узнаем после редиректа
  return { key: url.href, url: url.href };
}

export function skuFromUrl(href) {
  const m =
    String(href).match(/\/product\/(?:[^/?#]*-)?(\d{4,15})\/?(?:[?#]|$)/) ||
    String(href).match(/\/product\/(\d{4,15})/);
  return m ? m[1] : null;
}

async function acquire() {
  if (active < MAX_PARALLEL) {
    active++;
    return;
  }
  await new Promise((r) => waiters.push(r));
  active++;
}
function release() {
  active--;
  const next = waiters.shift();
  if (next) next();
}

async function getContext() {
  if (!ctxPromise) {
    ctxPromise = (async () => {
      let chromium;
      try {
        ({ chromium } = await import('playwright'));
      } catch {
        throw new Error(
          'Playwright не установлен. Выполни: npm install && npm run setup (или запусти демо: npm run demo)'
        );
      }
      const ctx = await chromium.launchPersistentContext(PROFILE_DIR, {
        headless: process.env.OZON_HEADLESS !== '0',
        locale: 'ru-RU',
        timezoneId: 'Asia/Yerevan',
        userAgent: UA,
        viewport: { width: 1366, height: 900 },
        args: ['--disable-blink-features=AutomationControlled'],
      });
      await ctx.addInitScript(() => {
        Object.defineProperty(navigator, 'webdriver', { get: () => undefined });
      });
      // картинки и шрифты не нужны — так быстрее
      await ctx.route('**/*', (route) => {
        const t = route.request().resourceType();
        if (t === 'image' || t === 'font' || t === 'media') return route.abort();
        return route.continue();
      });
      return ctx;
    })().catch((e) => {
      ctxPromise = null;
      throw e;
    });
  }
  return ctxPromise;
}

/** Выполняется внутри страницы товара. */
function extractFromPage() {
  const out = { title: null, price: null, oldPrice: null, currency: null, available: null, image: null };
  for (const s of document.querySelectorAll('script[type="application/ld+json"]')) {
    try {
      const json = JSON.parse(s.textContent);
      const items = Array.isArray(json) ? json : [json];
      const p = items.find((x) => x && (x['@type'] === 'Product' || x.offers));
      if (!p) continue;
      out.title = p.name || out.title;
      out.image = Array.isArray(p.image) ? p.image[0] : p.image || out.image;
      const offer = Array.isArray(p.offers) ? p.offers[0] : p.offers;
      if (offer) {
        if (offer.price != null) out.price = Number(String(offer.price).replace(/[^\d.]/g, ''));
        out.currency = offer.priceCurrency || out.currency;
        if (offer.availability) out.available = /InStock|PreOrder|LimitedAvailability/i.test(offer.availability);
      }
    } catch {
      /* битый JSON-LD — пропускаем */
    }
  }
  const html = document.documentElement.innerHTML;
  if (out.price == null) {
    const m = html.match(/"price":"(\d[\d\s ]*)"/);
    if (m) out.price = Number(m[1].replace(/\D/g, ''));
  }
  if (out.price == null) {
    const m = document.body.innerText.match(/(\d[\d\s  ]{2,})\s?(֏|₽|₸|Br)/);
    if (m) {
      out.price = Number(m[1].replace(/\D/g, ''));
      out.currency = { '֏': 'AMD', '₽': 'RUB', '₸': 'KZT', Br: 'BYN' }[m[2]];
    }
  }
  if (!out.title) {
    const h1 = document.querySelector('h1');
    out.title = h1 ? h1.textContent.trim() : document.title.replace(/\s*купить на OZON.*$/i, '').trim();
  }
  if (!out.image) {
    const og = document.querySelector('meta[property="og:image"]');
    if (og) out.image = og.content;
  }
  const text = document.body.innerText;
  if (/Этот товар закончился|Товар закончился|Нет в наличии|Сейчас нет в продаже/i.test(text)) out.available = false;
  else if (out.available == null && out.price) out.available = true;
  return out;
}

async function scrape(url) {
  const ctx = await getContext();
  const page = await ctx.newPage();
  try {
    await page.goto(url, { waitUntil: 'domcontentloaded', timeout: 45_000 });
    // антибот-страница обычно сама решается за несколько секунд
    for (let i = 0; i < 25; i++) {
      const title = await page.title();
      const blocked = /antibot|challenge|доступ ограничен/i.test(title);
      if (!blocked && /\/product\//.test(page.url())) break;
      await page.waitForTimeout(1000);
    }
    await page.waitForLoadState('domcontentloaded');
    await page.waitForTimeout(700);
    const data = await page.evaluate(extractFromPage);
    const finalUrl = page.url().split('?')[0];
    if (!data.price && !data.title) throw new Error('Не удалось прочитать карточку товара (возможно, сработал антибот)');
    return { ...data, sku: skuFromUrl(finalUrl), url: finalUrl };
  } finally {
    await page.close().catch(() => {});
  }
}

// ---------- демо-режим без браузера ----------
const MOCK = {
  '3117051557': { title: 'Gigabyte X870M A ELITE WF7 AMD X870E AM5 DDR5 Материнская плата', price: 103359 },
  '1761488063': { title: 'Patriot Memory Оперативная память Viper Xtreme 5 MPOWER DDR5, 6400 МГц, 2 x 16 ГБ (PVXR532G64C32KM)', price: 238663 },
  '1637461565': { title: 'Silicon Power Оперативная память XPOWER Zenith DDR5, 6000 МГц, 2 x 16 ГБ (SP032GXLWU60AFDH)', price: 253628 },
  '3602760079': { title: 'Блок питания Formula ATX 850W FV-850GM Gen.5 80+ gold (20+4pin) APFC 120mm fan 8xSATA Cab Manag RTL', price: 45284 },
  '5862170881': { title: 'Блок питания ASUS TUF GAMING 850W', price: 67522 },
  '2190651678': { title: 'Блок питания для ПК MSI MAG A850GL 306-7ZP8A24-CE0 (850W ATX 3.0)', price: 52498 },
  '1000000001': { title: 'Процессор AMD Ryzen 7 9800X3D OEM AM5', price: 245000 },
  '1000000002': { title: 'Видеокарта MSI GeForce RTX 5070 12 ГБ VENTUS 2X OC', price: 330000 },
  '1000000003': { title: 'SSD Samsung 990 PRO 2 ТБ M.2 NVMe PCIe 4.0', price: 98000, available: false },
};

function mockProduct(key) {
  const sku = /^\d+$/.test(key) ? key : '1000000002';
  const base = MOCK[sku] || { title: `Товар ${sku}`, price: 20000 + (Number(sku.slice(-5)) % 200) * 1000 };
  const jitter = 1 + (Math.sin(Date.now() / 60_000 + Number(sku.slice(-3))) * 0.02);
  return {
    sku,
    url: `${OZON_BASE}/product/${sku}/`,
    title: base.title,
    price: Math.round((base.price * jitter) / 10) * 10,
    currency: 'AMD',
    available: base.available ?? true,
    image: null,
  };
}

export const isMock = () => process.env.OZON_MOCK === '1';

/** Главная функция: вернуть товар (из кэша, если свежий). */
export async function getProduct(raw, { force = false } = {}) {
  const { key, url } = normalizeInput(raw);
  const hit = cache.get(key);
  if (!force && hit && Date.now() - hit.at < CACHE_TTL_MS) return { ...hit.data, cached: true };

  let data;
  if (isMock()) {
    await new Promise((r) => setTimeout(r, 350 + Math.random() * 400));
    data = mockProduct(key);
  } else {
    await acquire();
    try {
      data = await scrape(url);
    } finally {
      release();
    }
  }
  data = { ...data, fetchedAt: new Date().toISOString(), mock: isMock() };
  cache.set(key, { at: Date.now(), data });
  if (data.sku && data.sku !== key) cache.set(data.sku, { at: Date.now(), data });
  return { ...data, cached: false };
}

export async function shutdown() {
  if (ctxPromise) {
    const ctx = await ctxPromise.catch(() => null);
    await ctx?.close().catch(() => {});
  }
}
