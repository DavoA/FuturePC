import { test } from 'node:test';
import assert from 'node:assert/strict';
import { detect, compatibility, estimateFps, GAMES, specsOf } from '../web/engine.js';
import { normalizeInput, skuFromUrl } from '../server/ozon.js';
import { DEFAULT_BUILD } from '../server/store.js';

test('плата: берётся первый чипсет и mATX', () => {
  const mb = detect('motherboard', 'Gigabyte X870M A ELITE WF7 AMD X870E AM5 DDR5 Материнская плата');
  assert.equal(mb.chip, 'X870');
  assert.equal(mb.socket, 'AM5');
  assert.equal(mb.form, 'mATX');
  assert.equal(mb.wifi, 'Wi-Fi 7');
});

test('Intel-плата определяется как LGA1851', () => {
  const mb = detect('motherboard', 'ASUS TUF GAMING B860M-PLUS WIFI Intel B860 LGA 1851 DDR5');
  assert.equal(mb.socket, 'LGA1851');
});

test('память: кит, частота, CL', () => {
  const r = detect('ram', 'Patriot Memory Оперативная память Viper Xtreme 5 MPOWER DDR5, 6400 МГц, 2 x 16 ГБ (PVXR532G64C32KM)');
  assert.deepEqual([r.sticks, r.size, r.speed, r.cl, r.expo], [2, 32, 6400, 32, false]);
});

test('БП: мощность и сертификат', () => {
  const p = detect('psu', 'Блок питания Formula ATX 850W FV-850GM Gen.5 80+ gold (20+4pin)');
  assert.equal(p.watts, 850);
  assert.equal(p.cert, 'Gold');
  assert.equal(p.atx3, true);
});

test('5070 и 5070 Ti различаются', () => {
  assert.equal(detect('gpu', 'MSI RTX 5070 Ti 16G').name, 'GeForce RTX 5070 Ti');
  assert.equal(detect('gpu', 'Palit GeForce RTX 5070 12 ГБ').name, 'GeForce RTX 5070');
});

test('несовместимый сокет — ошибка', () => {
  const b = structuredClone(DEFAULT_BUILD);
  b.parts.motherboard.offer = null;
  b.parts.motherboard.name = 'ASUS TUF GAMING B860M-PLUS WIFI';
  const c = compatibility(b);
  assert.ok(c.some((x) => x.level === 'error' && /Сокет/.test(x.title)));
});

test('FPS считается и упирается в GPU в Cyberpunk 4K', () => {
  const s = specsOf(DEFAULT_BUILD);
  const r = estimateFps(s, GAMES.find((g) => g.id === 'cyberpunk'), '4k');
  assert.ok(r.fps > 30 && r.fps < 80);
  assert.equal(r.limit, 'gpu');
});

test('нормализация ввода Озона', () => {
  assert.equal(normalizeInput('3117051557').key, '3117051557');
  assert.equal(skuFromUrl('https://am.ozon.com/product/gigabyte-x870m-3117051557/?x=1'), '3117051557');
  assert.equal(normalizeInput('https://am.ozon.com/product/foo-1637461565/').key, '1637461565');
  assert.throws(() => normalizeInput('https://example.com/x'));
});

test('выбранный товар важнее старого названия', async () => {
  const { detectPart } = await import('../web/engine.js');
  const p = { status: 'planned', name: 'NVIDIA GeForce RTX 5070', offer: { title: 'Palit GeForce RTX 4060 Ti 8 ГБ' } };
  assert.equal(detectPart('gpu', p).name, 'GeForce RTX 4060 Ti');
});
