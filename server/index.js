// FuturePC — локальный сервер: отдаёт фронт, хранит сборку и ходит на Озон.
import http from 'node:http';
import os from 'node:os';
import fs from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
// флаги вместо переменных окружения — одинаково работают на Windows, macOS и Linux
if (process.argv.includes('--demo')) process.env.OZON_MOCK = '1';
if (process.argv.includes('--lan')) process.env.HOST ||= '0.0.0.0';
const { getProduct, isMock, shutdown, OZON_BASE } = await import('./ozon.js');
import { loadBuild, saveBuild } from './store.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const WEB_DIR = path.join(__dirname, '..', 'web');
const PORT = Number(process.env.PORT || 5173);
const HOST = process.env.HOST || '127.0.0.1';

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.ico': 'image/x-icon',
  '.json': 'application/json; charset=utf-8',
};

function send(res, status, body, headers = {}) {
  const isObj = typeof body === 'object' && !Buffer.isBuffer(body);
  res.writeHead(status, {
    'Content-Type': isObj ? 'application/json; charset=utf-8' : 'text/plain; charset=utf-8',
    'Cache-Control': 'no-store',
    ...headers,
  });
  res.end(isObj ? JSON.stringify(body) : body);
}

async function readBody(req, limit = 256 * 1024) {
  let size = 0;
  const chunks = [];
  for await (const c of req) {
    size += c.length;
    if (size > limit) throw Object.assign(new Error('Слишком большой запрос'), { status: 413 });
    chunks.push(c);
  }
  return JSON.parse(Buffer.concat(chunks).toString('utf8') || '{}');
}

async function serveStatic(req, res, pathname) {
  const rel = pathname === '/' ? 'index.html' : decodeURIComponent(pathname).replace(/^\/+/, '');
  const file = path.normalize(path.join(WEB_DIR, rel));
  if (!file.startsWith(WEB_DIR)) return send(res, 403, 'Forbidden');
  try {
    const data = await fs.readFile(file);
    res.writeHead(200, { 'Content-Type': MIME[path.extname(file)] || 'application/octet-stream', 'Cache-Control': 'no-cache' });
    res.end(data);
  } catch {
    send(res, 404, 'Not found');
  }
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, `http://${req.headers.host || 'localhost'}`);
  try {
    if (url.pathname === '/api/health') {
      return send(res, 200, { ok: true, mock: isMock(), ozon: OZON_BASE });
    }
    if (url.pathname === '/api/build' && req.method === 'GET') {
      return send(res, 200, await loadBuild());
    }
    if (url.pathname === '/api/build' && req.method === 'PUT') {
      return send(res, 200, await saveBuild(await readBody(req)));
    }
    if (url.pathname === '/api/ozon' && req.method === 'GET') {
      const q = url.searchParams.get('q');
      const force = url.searchParams.get('force') === '1';
      try {
        return send(res, 200, await getProduct(q, { force }));
      } catch (e) {
        return send(res, 502, { error: e.message || 'Ошибка Озона' });
      }
    }
    if (url.pathname.startsWith('/api/')) return send(res, 404, { error: 'Нет такого метода' });
    return serveStatic(req, res, url.pathname);
  } catch (e) {
    console.error(e);
    return send(res, e.status || 500, { error: e.message || 'Ошибка сервера' });
  }
});

server.listen(PORT, HOST, () => {
  console.log(`\n  FuturePC запущен:  http://${HOST === '0.0.0.0' ? 'localhost' : HOST}:${PORT}`);
  if (HOST === '0.0.0.0') {
    const ips = Object.values(os.networkInterfaces()).flat()
      .filter((i) => i && i.family === 'IPv4' && !i.internal).map((i) => i.address);
    for (const ip of ips) console.log(`  С телефона (та же Wi-Fi сеть):  http://${ip}:${PORT}`);
  }
  console.log(`  Озон: ${OZON_BASE}${isMock() ? '  (демо-режим, без реальных запросов)' : ''}\n`);
});

for (const sig of ['SIGINT', 'SIGTERM']) {
  process.on(sig, async () => {
    await shutdown();
    process.exit(0);
  });
}
