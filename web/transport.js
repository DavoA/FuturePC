// Транспорт: один и тот же интерфейс работает и как сайт (через Node-сервер),
// и внутри Android-приложения (через мост FuturePCNative, без сервера).
import { DEFAULT_BUILD } from './default-build.js';

const N = typeof window !== 'undefined' ? window.FuturePCNative : undefined;
export const isNative = !!N;

const pending = new Map();
let seq = 0;
if (isNative) {
  window.__fpcResolve = (id, ok, payload) => {
    const p = pending.get(id);
    if (!p) return;
    pending.delete(id);
    let data = {};
    try { data = JSON.parse(payload); } catch {}
    if (ok) p.resolve(data);
    else p.reject(Object.assign(new Error(data.error || 'Ошибка Озона'), { code: data.code, url: data.url }));
  };
}

/** Дополняет сохранённую сборку недостающими слотами. */
function withDefaults(build) {
  const base = structuredClone(DEFAULT_BUILD);
  if (!build || typeof build !== 'object') return base;
  return { ...base, ...build, parts: { ...base.parts, ...(build.parts || {}) } };
}

async function nativeApi(path, opts) {
  const u = new URL(path, location.href);
  switch (u.pathname) {
    case '/api/health':
      return { ok: true, mock: false, native: true, version: N.version?.() };
    case '/api/build':
      if (opts.method === 'PUT') {
        N.saveBuild(opts.body);
        return JSON.parse(opts.body);
      }
      try { return withDefaults(JSON.parse(N.loadBuild() || 'null')); } catch { return withDefaults(null); }
    case '/api/ozon': {
      const id = `r${++seq}`;
      return new Promise((resolve, reject) => {
        pending.set(id, { resolve, reject });
        N.fetchOzon(id, u.searchParams.get('q') || '', u.searchParams.get('force') === '1');
        // на всякий случай — не ждать вечно
        setTimeout(() => {
          if (pending.delete(id)) reject(new Error('Озон не ответил за минуту'));
        }, 70_000);
      });
    }
    default:
      throw new Error('Нет такого метода');
  }
}

export async function api(path, opts = {}) {
  if (isNative) return nativeApi(path, opts);
  const r = await fetch(path, { headers: { 'Content-Type': 'application/json' }, ...opts });
  const data = await r.json().catch(() => ({}));
  if (!r.ok) throw Object.assign(new Error(data.error || `HTTP ${r.status}`), { code: data.code });
  return data;
}

export const native = {
  openOzonCheck: (url) => N?.openOzonCheck(url),
  takeSharedText: () => (N?.takeSharedText?.() || ''),
};
