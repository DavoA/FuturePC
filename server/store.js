// Хранение сборки в data/build.json (простая файловая БД).
import fs from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const DATA_DIR = path.join(__dirname, '..', 'data');
const FILE = path.join(DATA_DIR, 'build.json');

import { DEFAULT_BUILD } from '../web/default-build.js';

export { DEFAULT_BUILD };
export const SLOTS = ['cpu', 'cooler', 'motherboard', 'ram', 'gpu', 'ssd', 'psu', 'case'];

const STATUSES = new Set(['none', 'planned', 'bought']);

function sanitize(input) {
  const build = structuredClone(DEFAULT_BUILD);
  if (!input || typeof input !== 'object') return build;
  if (typeof input.name === 'string') build.name = input.name.slice(0, 80);
  for (const slot of SLOTS) {
    const p = input.parts?.[slot];
    if (!p || typeof p !== 'object') continue;
    const t = build.parts[slot];
    t.status = STATUSES.has(p.status) ? p.status : 'none';
    t.name = typeof p.name === 'string' ? p.name.slice(0, 200) : '';
    t.sku = typeof p.sku === 'string' ? p.sku.slice(0, 300) : '';
    t.paid = Number.isFinite(p.paid) && p.paid >= 0 ? p.paid : null;
    t.offer = p.offer && typeof p.offer === 'object' ? {
      sku: String(p.offer.sku ?? '').slice(0, 20),
      url: String(p.offer.url ?? '').slice(0, 500),
      title: String(p.offer.title ?? '').slice(0, 300),
      price: Number.isFinite(p.offer.price) ? p.offer.price : null,
      currency: String(p.offer.currency ?? 'AMD').slice(0, 5),
      available: typeof p.offer.available === 'boolean' ? p.offer.available : null,
      image: p.offer.image ? String(p.offer.image).slice(0, 500) : null,
      fetchedAt: p.offer.fetchedAt ? String(p.offer.fetchedAt).slice(0, 40) : null,
    } : null;
  }
  return build;
}

export async function loadBuild() {
  try {
    return sanitize(JSON.parse(await fs.readFile(FILE, 'utf8')));
  } catch {
    return structuredClone(DEFAULT_BUILD);
  }
}

export async function saveBuild(input) {
  const build = sanitize(input);
  build.updatedAt = new Date().toISOString();
  await fs.mkdir(DATA_DIR, { recursive: true });
  const tmp = FILE + '.tmp';
  await fs.writeFile(tmp, JSON.stringify(build, null, 2));
  await fs.rename(tmp, FILE);
  return build;
}
