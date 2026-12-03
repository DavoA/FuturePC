import { createScene } from './scene.js';
import {
  SLOTS, GAMES, RESOLUTIONS, detectPart, partText, specsOf, totals, priceOf, power,
  compatibility, estimateFps, fpsTier, formatAmd,
} from './engine.js';
import { api, isNative, native } from './transport.js';

const $ = (s, el = document) => el.querySelector(s);
const $$ = (s, el = document) => [...el.querySelectorAll(s)];
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
const slotById = Object.fromEntries(SLOTS.map((s) => [s.id, s]));

const POLL_MS = 3 * 60_000;
const LS_KEY = 'futurepc.build';

const state = {
  build: null,
  selected: null,
  server: false,
  mock: false,
  res: '1440p',
  upscale: false,
  trends: {}, // slot -> 'up' | 'down'
  tab: 'specs',
  exploded: false,
};

// ---------- API ----------
let saveTimer;
function save() {
  state.build.updatedAt = new Date().toISOString();
  try { localStorage.setItem(LS_KEY, JSON.stringify(state.build)); } catch {}
  if (!state.server) return;
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => api('/api/build', { method: 'PUT', body: JSON.stringify(state.build) }).catch(() => toast('Не удалось сохранить на сервере')), 400);
}

async function fetchOffer(slot, query, { force = false, silent = false } = {}) {
  const part = state.build.parts[slot];
  const prev = part.offer?.price;
  const prevSku = part.offer?.sku;
  const data = await api(`/api/ozon?q=${encodeURIComponent(query)}${force ? '&force=1' : ''}`);
  part.offer = {
    sku: data.sku || '', url: data.url, title: data.title, price: data.price, currency: data.currency || 'AMD',
    available: data.available, image: data.image, fetchedAt: data.fetchedAt,
  };
  const sameItem = prevSku && data.sku && prevSku === data.sku;
  if (data.sku) part.sku = data.sku;
  // другой товар — название детали меняется вместе с ним
  if (data.title && (!part.name || !sameItem)) part.name = shortName(data.title);
  if (prev != null && data.price != null && prev !== data.price && prevSku === data.sku) {
    state.trends[slot] = data.price > prev ? 'up' : 'down';
    if (!silent) toast(`${slotById[slot].label}: ${data.price > prev ? 'подорожал' : 'подешевел'} на ${formatAmd(Math.abs(data.price - prev))}`);
  }
  return part.offer;
}

function shortName(title) {
  return String(title)
    .replace(/^(Материнская плата|Оперативная память|Блок питания( для ПК)?|Видеокарта|Процессор|Корпус|SSD|Кулер)\s*/i, '')
    .replace(/\s*Материнская плата\s*$/i, '')
    .slice(0, 90);
}

// ---------- рендер ----------
let scene;

function render() {
  renderSummary();
  renderList();
  renderSpecs();
  renderCompat();
  renderGames();
  scene.update(state.build, state.selected);
  $('#buildName').value = state.build.name;
}

function animateNumber(el, to, currency = 'AMD') {
  const from = Number(el.dataset.v || 0);
  el.dataset.v = to;
  if (!Number.isFinite(to)) { el.textContent = '—'; return; }
  const t0 = performance.now(), dur = 900;
  const step = (now) => {
    const k = Math.min(1, (now - t0) / dur);
    const e = 1 - Math.pow(1 - k, 4);
    el.firstChild ? (el.firstChild.nodeValue = formatAmd(from + (to - from) * e, currency)) : (el.textContent = formatAmd(from + (to - from) * e, currency));
    if (k < 1) requestAnimationFrame(step);
  };
  if (!el.firstChild) el.textContent = ' ';
  requestAnimationFrame(step);
}

function renderSummary() {
  const t = totals(state.build);
  const prog = $('#progress');
  prog.innerHTML = `<span class="count">${t.boughtCount}<small>/${t.slots}</small></span>` +
    SLOTS.map((s) => `<button class="cell" data-slot="${s.id}" data-status="${state.build.parts[s.id].status}" title="${esc(s.label)}">${s.short}</button>`).join('');
  $$('.cell', prog).forEach((c) => c.addEventListener('click', () => select(c.dataset.slot, true)));

  animateNumber($('#sumBought'), t.bought);
  animateNumber($('#sumLeft'), t.left);
  animateNumber($('#sumTotal'), t.total);
  const totalEl = $('#sumTotal');
  totalEl.querySelector('small')?.remove();
  if (t.unknown) totalEl.insertAdjacentHTML('beforeend', `<small>+${t.unknown} без цены</small>`);
}

function renderList() {
  const ul = $('#partList');
  ul.innerHTML = SLOTS.map((s) => {
    const p = state.build.parts[s.id];
    const price = priceOf(p);
    const trend = state.trends[s.id];
    let priceHtml = '';
    if (p.status !== 'none') {
      const na = p.status === 'planned' && p.offer && p.offer.available === false;
      const sub = p.status === 'bought' ? 'куплено' : p.offer ? (na ? 'нет в наличии' : 'Озон') : 'без цены';
      priceHtml = `<span class="${na ? 'na' : ''}">${price != null ? formatAmd(price, p.offer?.currency) : '—'}</span>${trend ? `<span class="trend">${trend === 'up' ? '↑' : '↓'}</span>` : ''}<small>${sub}</small>`;
    }
    return `<li class="part-row ${state.selected === s.id ? 'active' : ''}" tabindex="0" data-slot="${s.id}" data-status="${p.status}">
      <span class="code">${s.short}</span>
      <span class="meta"><span class="label">${esc(s.label)}</span><span class="name">${esc(p.status === 'none' ? 'Не выбрано' : p.name || p.offer?.title || 'Без названия')}</span></span>
      <span class="price ${trend ? `flash-${trend}` : ''}">${priceHtml}</span>
    </li>`;
  }).join('');
  $$('.part-row', ul).forEach((li) => {
    li.addEventListener('click', () => select(li.dataset.slot, true));
    li.addEventListener('keydown', (e) => (e.key === 'Enter' || e.key === ' ') && (e.preventDefault(), select(li.dataset.slot, true)));
    li.addEventListener('mouseenter', () => scene.focus(li.dataset.slot));
  });
}

function stTag(slot) {
  const st = state.build.parts[slot].status;
  if (st === 'none') return '';
  return `<span class="st ${st}">${st === 'bought' ? 'КУПЛЕНО' : 'ПЛАН'}</span>`;
}

function renderSpecs() {
  const s = specsOf(state.build);
  const p = state.build.parts;
  const rows = [];
  const row = (slot, v, d) => rows.push({ slot, v, d });

  row('cpu', s.cpu?.name, s.cpu && `${s.cpu.cores} ядер / ${s.cpu.threads} потоков · до ${s.cpu.boost} ГГц · ${s.cpu.tdp} Вт${s.cpu.x3d ? ' · 3D V-Cache' : ''}`);
  row('gpu', s.gpu?.name, s.gpu && `${s.gpu.vram} ГБ видеопамяти · ${s.gpu.tdp} Вт · ${s.gpu.up}`);
  row('ram', s.ram?.size ? `${s.ram.size} ГБ ${s.ram.type}` : null, s.ram && [s.ram.sticks && `${s.ram.sticks} × ${s.ram.size / s.ram.sticks} ГБ`, s.ram.speed && `${s.ram.speed} МГц`, s.ram.cl && `CL${s.ram.cl}`, s.ram.expo === true ? 'EXPO' : s.ram.expo === false ? 'XMP' : null].filter(Boolean).join(' · '));
  row('motherboard', s.motherboard ? `${s.motherboard.chip} · ${s.motherboard.socket}` : null, s.motherboard && [s.motherboard.form, s.motherboard.mem, s.motherboard.wifi].filter(Boolean).join(' · '));
  row('ssd', s.ssd?.size ? (s.ssd.size >= 1000 ? `${s.ssd.size / 1000} ТБ` : `${s.ssd.size} ГБ`) : null, s.ssd && [s.ssd.nvme && 'NVMe M.2', s.ssd.gen].filter(Boolean).join(' · '));
  row('psu', s.psu?.watts ? `${s.psu.watts} Вт` : null, s.psu && [s.psu.cert && `80+ ${s.psu.cert}`, s.psu.atx3 && 'ATX 3.x / 12V-2x6'].filter(Boolean).join(' · '));
  row('cooler', s.cooler?.type, null);
  row('case', s.case ? `Формат ${s.case.form}` : null, null);

  const pw = power(s);
  const watts = s.psu?.watts || pw.recommended || 1;
  const scale = Math.max(watts, pw.recommended, pw.typical) * 1.05;

  $('#specsPanel').innerHTML = `
    <div class="specs">
      ${rows.map((r, i) => {
        const part = p[r.slot];
        const fallback = part.status !== 'none' ? (part.name || part.offer?.title) : null;
        const v = r.v || fallback;
        return `<div class="spec ${v ? '' : 'empty'}" style="animation-delay:${i * 40}ms">
          <div class="k"><span>${esc(slotById[r.slot].label)}</span>${stTag(r.slot)}</div>
          <div class="v">${esc(v || 'Не выбрано')}</div>
          <div class="d">${esc(r.d || (v && !r.v ? 'Модель не распознана — характеристики неизвестны' : ''))}</div>
        </div>`;
      }).join('')}
    </div>
    <div class="power-bar">
      <h3>Энергопотребление</h3>
      <div class="bar"><div class="fill" style="width:0"></div><div class="rec" style="left:0"></div></div>
      <div class="row"><span>Под игровой нагрузкой ≈ <b>${pw.typical} Вт</b></span><span>Рекомендуемый БП: <b>${pw.recommended} Вт</b>${s.psu?.watts ? ` · твой: <b>${s.psu.watts} Вт</b>` : ''}</span></div>
    </div>`;
  requestAnimationFrame(() => {
    $('#specsPanel .fill').style.width = `${(pw.typical / scale) * 100}%`;
    $('#specsPanel .rec').style.left = `${(pw.recommended / scale) * 100}%`;
  });
}

function renderCompat() {
  const list = compatibility(state.build);
  const icon = { ok: '✓', info: 'i', warn: '!', error: '✕' };
  const errors = list.filter((x) => x.level === 'error').length;
  const warns = list.filter((x) => x.level === 'warn').length;
  const badge = $('#compatBadge');
  badge.textContent = errors ? errors : warns ? warns : list.length ? '✓' : '';
  badge.className = `badge ${errors ? 'bad' : ''}`;
  const sorted = [...list].sort((a, b) => ['error', 'warn', 'info', 'ok'].indexOf(a.level) - ['error', 'warn', 'info', 'ok'].indexOf(b.level));
  $('#compatPanel').innerHTML = sorted.length
    ? `<div class="compat">${sorted.map((c, i) => `<div class="cx" data-level="${c.level}" style="animation-delay:${i * 50}ms"><span class="ic">${icon[c.level]}</span><div><div class="t">${esc(c.title)}</div><div class="x">${esc(c.text)}</div></div></div>`).join('')}</div>`
    : `<p class="empty-note">Выбери процессор и плату — здесь появятся проверки совместимости.</p>`;
}

function renderGames() {
  const s = specsOf(state.build);
  $$('#resSeg button').forEach((b) => b.classList.toggle('on', b.dataset.res === state.res));
  $('#upscale').checked = state.upscale;
  const list = $('#gamesList');
  if (!s.cpu || !s.gpu) {
    list.innerHTML = `<p class="empty-note">Нужны процессор и видеокарта с распознанной моделью — тогда посчитаю FPS.</p>`;
    $('#gamesNote').textContent = '';
    return;
  }
  const res = GAMES.map((g) => ({ g, r: estimateFps(s, g, state.res, state.upscale) }));
  const max = Math.max(165, ...res.map((x) => x.r.fps));
  const scaleMax = max > 400 ? Math.ceil(max / 100) * 100 : max > 240 ? 300 : 240;
  const limitLabel = { gpu: 'GPU', cpu: 'CPU', cap: 'ЛИМИТ' };
  list.innerHTML = res.map(({ g, r }, i) => `
    <div class="game" style="animation-delay:${i * 35}ms">
      <div><div class="gn">${esc(g.name)}</div><div class="gp">${esc(g.preset)} · ${RESOLUTIONS[state.res].label}</div></div>
      <div class="track">
        <div class="bar" data-w="${Math.min(100, (r.fps / scaleMax) * 100)}"></div>
        ${[60, 144].filter((m) => m < scaleMax).map((m) => `<div class="mark" style="left:${(m / scaleMax) * 100}%"><span>${m}</span></div>`).join('')}
      </div>
      <div class="fps"><b data-fps="${r.fps}">0<small>fps</small></b><i>${fpsTier(r.fps)}<span class="tag" title="Что ограничивает FPS">${limitLabel[r.limit]}</span></i></div>
    </div>`).join('');
  requestAnimationFrame(() => {
    $$('.game .bar', list).forEach((b) => (b.style.width = `${b.dataset.w}%`));
    $$('.game .fps b', list).forEach((b) => {
      const to = Number(b.dataset.fps), t0 = performance.now();
      const step = (now) => {
        const k = Math.min(1, (now - t0) / 900);
        b.firstChild.nodeValue = Math.round(to * (1 - Math.pow(1 - k, 3)));
        if (k < 1) requestAnimationFrame(step);
      };
      requestAnimationFrame(step);
    });
  });
  const mfg = /RTX 50/.test(s.gpu.name);
  $('#gamesNote').textContent =
    `Примерная оценка для ${s.cpu.name} + ${s.gpu.name}${s.ram?.size ? ` + ${s.ram.size} ГБ` : ''}: считается по относительной производительности железа и типичным результатам тестов, реальные цифры зависят от сцены, драйверов и настроек. ` +
    (mfg ? 'С генерацией кадров DLSS 4 (MFG ×2–×4) в одиночных играх FPS на экране будет кратно выше. ' : '') +
    'GPU/CPU — что упирается первым.';
}

// ---------- редактор детали ----------
function select(slot, openSheet = false) {
  state.selected = slot;
  if (slot && openSheet) openEditor(slot);
  if (!slot) closeEditor();
  render();
}

function openEditor(slot) {
  const s = slotById[slot];
  $('#sheetCode').textContent = s.short;
  $('#sheetTitle').textContent = s.label;
  fillEditor();
  $('#sheet').classList.add('open');
  $('#sheet').setAttribute('aria-hidden', 'false');
  $('#sheetBackdrop').hidden = false;
  scene.focus(slot);
}

function closeEditor() {
  $('#sheet').classList.remove('open');
  $('#sheet').setAttribute('aria-hidden', 'true');
  $('#sheetBackdrop').hidden = true;
}

function fillEditor() {
  const slot = state.selected;
  if (!slot) return;
  const p = state.build.parts[slot];
  $$('#statusSeg button').forEach((b) => b.classList.toggle('on', b.dataset.status === p.status));
  $('#fName').value = p.name || '';
  $('#fSku').value = p.sku || '';
  $('#ozonErr').hidden = true;
  $('#paidField').hidden = p.status !== 'bought';
  $('#fPaid').value = p.paid ?? '';
  $('#fPaid').placeholder = p.offer?.price ? String(p.offer.price) : '';
  renderOffer();
  renderDetected();
}

function timeAgo(iso) {
  if (!iso) return '';
  const m = Math.round((Date.now() - new Date(iso).getTime()) / 60000);
  if (m < 1) return 'только что';
  if (m < 60) return `${m} мин назад`;
  const h = Math.round(m / 60);
  return h < 24 ? `${h} ч назад` : new Date(iso).toLocaleDateString('ru-RU');
}

function renderOffer(loading = false) {
  const card = $('#offerCard');
  const p = state.build.parts[state.selected];
  if (loading) {
    card.hidden = false;
    card.className = 'offer loading';
    card.innerHTML = '<div class="skeleton" style="width:90%"></div><div class="skeleton" style="width:60%"></div><div class="skeleton" style="width:40%;height:30px"></div>';
    return;
  }
  if (!p.offer) { card.hidden = true; return; }
  const o = p.offer;
  card.hidden = false;
  card.className = 'offer';
  card.innerHTML = `
    ${o.image ? `<img class="img" src="${esc(o.image)}" alt="" referrerpolicy="no-referrer" />` : ''}
    <div class="ot">${esc(o.title)}</div>
    <div class="op">${formatAmd(o.price, o.currency)}</div>
    <div class="row">
      <span class="avail ${o.available === false ? 'no' : 'yes'}">${o.available === false ? 'Нет в наличии' : 'В наличии'}</span>
      <span>обновлено ${timeAgo(o.fetchedAt)}${state.mock ? ' · демо' : ''}</span>
    </div>
    <div class="row">
      ${o.url ? `<a href="${esc(o.url)}" target="_blank" rel="noopener">Открыть на Озоне ↗</a>` : '<span></span>'}
      <button class="btn ghost" type="button" id="offerRefresh" style="height:32px">Обновить</button>
    </div>`;
  $('#offerRefresh').addEventListener('click', () => lookup(true));
}

function renderDetected() {
  const slot = state.selected;
  const p = state.build.parts[slot];
  const d = detectPart(slot, p);
  const box = $('#detected');
  if (!d || p.status === 'none') {
    box.innerHTML = p.status !== 'none' && partText(p)
      ? '<div class="warn">Модель не распознана. Напиши в названии точную модель (например, «RTX 5070» или «9800X3D»), чтобы посчитать характеристики и FPS.</div>'
      : '';
    return;
  }
  const map = {
    cpu: [['Модель', d.name], ['Сокет', d.socket], ['Ядра', `${d.cores} / ${d.threads}`], ['TDP', `${d.tdp} Вт`]],
    gpu: [['Модель', d.name], ['Видеопамять', `${d.vram} ГБ`], ['TDP', `${d.tdp} Вт`], ['Рек. БП', `${d.psu} Вт`]],
    motherboard: [['Чипсет', d.chip], ['Сокет', d.socket], ['Формат', d.form], ['Память', d.mem]],
    ram: [['Объём', d.size ? `${d.size} ГБ` : '?'], ['Частота', d.speed ? `${d.speed} МГц` : '?'], ['Тайминг', d.cl ? `CL${d.cl}` : '?'], ['Профиль', d.expo === true ? 'EXPO' : d.expo === false ? 'XMP' : '?']],
    psu: [['Мощность', d.watts ? `${d.watts} Вт` : '?'], ['Сертификат', d.cert || '?'], ['ATX 3.x', d.atx3 ? 'да' : 'не видно']],
    ssd: [['Объём', d.size ? `${d.size} ГБ` : '?'], ['Интерфейс', d.gen || (d.nvme ? 'NVMe' : '?')]],
    cooler: [['Тип', d.type]],
    case: [['Формат', d.form]],
  }[slot] || [];
  box.innerHTML = map.map(([k, v]) => `<div><span>${esc(k)}</span><b>${esc(v ?? '?')}</b></div>`).join('');
}

async function lookup(force = false) {
  const slot = state.selected;
  const q = $('#fSku').value.trim();
  const err = $('#ozonErr');
  err.hidden = true;
  if (!q) { err.textContent = 'Введи артикул или вставь ссылку с Озона'; err.hidden = false; return; }
  if (!state.server) { err.textContent = 'Сервер не запущен — открой приложение через npm start'; err.hidden = false; return; }
  const btn = $('#ozonBtn');
  btn.disabled = true;
  btn.textContent = '…';
  renderOffer(true);
  const p = state.build.parts[slot];
  const prev = { status: p.status, sku: p.sku };
  try {
    if (p.status === 'none') p.status = 'planned';
    p.sku = q;
    await fetchOffer(slot, q, { force });
    save();
    fillEditor();
    render();
  } catch (e) {
    if (!p.offer) { p.status = prev.status; p.sku = prev.sku; }
    err.textContent = e.message;
    if (isNative && e.code === 'antibot') {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'btn ghost';
      b.style.cssText = 'height:32px;margin-left:10px';
      b.textContent = 'Пройти проверку';
      b.addEventListener('click', () => native.openOzonCheck(e.url || `https://am.ozon.com/product/${q}/`));
      err.appendChild(b);
    }
    err.hidden = false;
    renderOffer();
  } finally {
    btn.disabled = false;
    btn.textContent = 'Найти';
  }
}

// ---------- обновление цен ----------
let refreshing = false;
async function refreshAll({ force = false, silent = false } = {}) {
  if (!state.server || refreshing) return;
  const targets = SLOTS.filter((s) => {
    const p = state.build.parts[s.id];
    return p.status === 'planned' && (p.sku || p.offer?.sku);
  });
  if (!targets.length) { if (!silent) toast('Нет деталей с артикулом для обновления'); return; }
  refreshing = true;
  const btn = $('#refreshAll');
  btn.classList.add('spin');
  let ok = 0, fail = 0;
  await Promise.all(targets.map(async (s) => {
    const p = state.build.parts[s.id];
    try { await fetchOffer(s.id, p.offer?.sku || p.sku, { force, silent }); ok++; } catch { fail++; }
  }));
  refreshing = false;
  btn.classList.remove('spin');
  save();
  render();
  if (state.selected) fillEditor();
  if (!silent) toast(fail ? `Обновлено ${ok}, ошибок ${fail}` : `Цены обновлены (${ok})`);
  setTimeout(() => { state.trends = {}; }, 60_000);
}

// ---------- мелочи ----------
let toastTimer;
function toast(msg) {
  const t = $('#toast');
  t.textContent = msg;
  t.hidden = false;
  t.style.animation = 'none';
  void t.offsetWidth;
  t.style.animation = '';
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => (t.hidden = true), 2800);
}

function setLive(stateName, text) {
  const el = $('#liveBadge');
  el.dataset.state = stateName;
  el.querySelector('span').textContent = text;
}

function moveInk() {
  const active = $(`.tab[data-tab="${state.tab}"]`);
  const ink = $('#tabInk');
  ink.style.left = `${active.offsetLeft}px`;
  ink.style.width = `${active.offsetWidth}px`;
}

function bind() {
  $$('.tab').forEach((t) => t.addEventListener('click', () => {
    state.tab = t.dataset.tab;
    $$('.tab').forEach((x) => x.classList.toggle('active', x === t));
    $$('.panel').forEach((p) => p.classList.toggle('active', p.dataset.panel === state.tab));
    moveInk();
    if (state.tab === 'games') renderGames();
    if (state.tab === 'specs') renderSpecs();
    if (state.tab === 'compat') renderCompat();
  }));
  window.addEventListener('resize', moveInk);

  $$('[data-view]').forEach((b) => b.addEventListener('click', () => scene.view(b.dataset.view)));
  $('#explodeBtn').addEventListener('click', (e) => {
    state.exploded = !state.exploded;
    e.currentTarget.setAttribute('aria-pressed', state.exploded);
    e.currentTarget.textContent = state.exploded ? 'Собрать' : 'Разобрать';
    scene.setExploded(state.exploded);
  });

  $$('#resSeg button').forEach((b) => b.addEventListener('click', () => { state.res = b.dataset.res; renderGames(); }));
  $('#upscale').addEventListener('change', (e) => { state.upscale = e.target.checked; renderGames(); });

  $('#buildName').addEventListener('change', (e) => { state.build.name = e.target.value.trim() || 'Мой будущий ПК'; save(); });
  $('#refreshAll').addEventListener('click', () => refreshAll({ force: true }));

  // редактор
  $('#sheetClose').addEventListener('click', () => select(null));
  $('#sheetDone').addEventListener('click', () => select(null));
  $('#sheetBackdrop').addEventListener('click', () => select(null));
  document.addEventListener('keydown', (e) => e.key === 'Escape' && state.selected && select(null));
  $$('#statusSeg button').forEach((b) => b.addEventListener('click', () => {
    const p = state.build.parts[state.selected];
    p.status = b.dataset.status;
    if (p.status === 'bought' && p.paid == null && p.offer?.price) p.paid = p.offer.price;
    save();
    fillEditor();
    render();
    if (p.status === 'bought') toast(`${slotById[state.selected].label} — куплено ✓`);
  }));
  $('#fName').addEventListener('input', (e) => {
    const p = state.build.parts[state.selected];
    p.name = e.target.value;
    if (p.status === 'none' && p.name.trim()) {
      p.status = 'planned';
      $$('#statusSeg button').forEach((b) => b.classList.toggle('on', b.dataset.status === 'planned'));
    }
    renderDetected();
    save();
    renderSummary(); renderList(); renderSpecs(); renderCompat(); renderGames();
    scene.update(state.build, state.selected);
  });
  $('#ozonForm').addEventListener('submit', (e) => { e.preventDefault(); lookup(true); });
  $('#fPaid').addEventListener('input', (e) => {
    const v = e.target.value === '' ? null : Number(e.target.value);
    state.build.parts[state.selected].paid = Number.isFinite(v) ? v : null;
    save();
    renderSummary(); renderList();
  });
  $('#resetPart').addEventListener('click', () => {
    state.build.parts[state.selected] = { status: 'none', name: '', sku: '', paid: null, offer: null };
    save();
    fillEditor();
    render();
  });
}

// ---------- ссылка «Поделиться» из приложения Озона ----------
function showShare(text) {
  if (!text) return;
  state.share = text;
  const bar = $('#shareBar');
  bar.querySelector('.share-slots').innerHTML = SLOTS.map((s) => `<button class="chip" data-slot="${s.id}">${esc(s.label)}</button>`).join('');
  $$('.share-slots .chip', bar).forEach((c) => c.addEventListener('click', () => {
    const slot = c.dataset.slot;
    hideShare();
    select(slot, true);
    $('#fSku').value = text;
    lookup(true);
  }));
  bar.hidden = false;
}
function hideShare() {
  state.share = null;
  $('#shareBar').hidden = true;
}

// хуки для Android-приложения
window.__fpcBack = () => {
  if (state.selected) { select(null); return true; }
  if (state.share) { hideShare(); return true; }
  return false;
};
window.__fpcOzonChecked = () => (state.selected ? lookup(true) : refreshAll({ force: true }));
window.__fpcResume = () => state.build && refreshAll({ silent: true });
window.__fpcShared = (text) => showShare(text);

// ---------- старт ----------
async function init() {
  scene = createScene($('#viewport'), {
    onSelect: (id) => select(id, !!id),
    onHover: (id, e) => {
      const tip = $('#tooltip');
      if (!id) { tip.hidden = true; return; }
      const p = state.build.parts[id];
      const wrap = $('.viewport-wrap').getBoundingClientRect();
      const price = priceOf(p);
      tip.innerHTML = `<b>${esc(slotById[id].label)}</b>${esc(p.status === 'none' ? 'Не выбрано — кликни, чтобы добавить' : p.name || p.offer?.title || '—')}${price != null ? `<br>${formatAmd(price, p.offer?.currency)}` : ''}`;
      tip.style.left = `${e.clientX - wrap.left}px`;
      tip.style.top = `${e.clientY - wrap.top}px`;
      tip.hidden = false;
    },
  });
  bind();

  try {
    const h = await api('/api/health');
    state.server = true;
    state.mock = h.mock;
    state.build = await api('/api/build');
    setLive(h.mock ? 'demo' : 'live', h.mock ? 'Демо-режим' : 'Озон онлайн');
    if (isNative) document.documentElement.classList.add('native');
  } catch {
    state.server = false;
    try { state.build = JSON.parse(localStorage.getItem(LS_KEY)); } catch {}
    const mod = await import('./default-build.js');
    state.build ||= structuredClone(mod.DEFAULT_BUILD);
    setLive('offline', 'Без сервера');
  }

  render();
  moveInk();
  scene.assemble();
  $('#shareClose').addEventListener('click', hideShare);
  if (isNative) showShare(native.takeSharedText());

  if (state.server) {
    // подтянуть цены для деталей, у которых есть артикул, но ещё нет карточки
    const missing = SLOTS.some((s) => {
      const p = state.build.parts[s.id];
      return p.status === 'planned' && p.sku && !p.offer;
    });
    setTimeout(() => refreshAll({ silent: !missing }), missing ? 600 : 2000);
    setInterval(() => refreshAll({ silent: true }), POLL_MS);
  }
}

init();
