// Каталог железа, распознавание моделей по названию, совместимость,
// энергопотребление и оценка FPS. Чистый модуль без DOM — работает и в Node (тесты).

// ---------- слоты ----------
export const SLOTS = [
  { id: 'cpu', label: 'Процессор', short: 'CPU' },
  { id: 'cooler', label: 'Охлаждение', short: 'COOL' },
  { id: 'motherboard', label: 'Материнская плата', short: 'MB' },
  { id: 'ram', label: 'Оперативная память', short: 'RAM' },
  { id: 'gpu', label: 'Видеокарта', short: 'GPU' },
  { id: 'ssd', label: 'Накопитель', short: 'SSD' },
  { id: 'psu', label: 'Блок питания', short: 'PSU' },
  { id: 'case', label: 'Корпус', short: 'CASE' },
];

// ---------- процессоры ----------
// game — игровой индекс (9800X3D = 100)
export const CPUS = [
  { re: /9950X3D/i, name: 'Ryzen 9 9950X3D', socket: 'AM5', cores: 16, threads: 32, boost: 5.7, tdp: 170, game: 101, x3d: true },
  { re: /9900X3D/i, name: 'Ryzen 9 9900X3D', socket: 'AM5', cores: 12, threads: 24, boost: 5.5, tdp: 120, game: 96, x3d: true },
  { re: /9800X3D/i, name: 'Ryzen 7 9800X3D', socket: 'AM5', cores: 8, threads: 16, boost: 5.2, tdp: 120, game: 100, x3d: true },
  { re: /7950X3D/i, name: 'Ryzen 9 7950X3D', socket: 'AM5', cores: 16, threads: 32, boost: 5.7, tdp: 120, game: 89, x3d: true },
  { re: /7800X3D/i, name: 'Ryzen 7 7800X3D', socket: 'AM5', cores: 8, threads: 16, boost: 5.0, tdp: 120, game: 88, x3d: true },
  { re: /7600X3D/i, name: 'Ryzen 5 7600X3D', socket: 'AM5', cores: 6, threads: 12, boost: 4.7, tdp: 65, game: 82, x3d: true },
  { re: /9950X(?!3D)/i, name: 'Ryzen 9 9950X', socket: 'AM5', cores: 16, threads: 32, boost: 5.7, tdp: 170, game: 82 },
  { re: /9900X(?!3D)/i, name: 'Ryzen 9 9900X', socket: 'AM5', cores: 12, threads: 24, boost: 5.6, tdp: 120, game: 80 },
  { re: /9700X/i, name: 'Ryzen 7 9700X', socket: 'AM5', cores: 8, threads: 16, boost: 5.5, tdp: 65, game: 78 },
  { re: /9600X/i, name: 'Ryzen 5 9600X', socket: 'AM5', cores: 6, threads: 12, boost: 5.4, tdp: 65, game: 74 },
  { re: /\b9600\b/i, name: 'Ryzen 5 9600', socket: 'AM5', cores: 6, threads: 12, boost: 5.2, tdp: 65, game: 72 },
  { re: /7700X/i, name: 'Ryzen 7 7700X', socket: 'AM5', cores: 8, threads: 16, boost: 5.4, tdp: 105, game: 76 },
  { re: /\b7700\b/i, name: 'Ryzen 7 7700', socket: 'AM5', cores: 8, threads: 16, boost: 5.3, tdp: 65, game: 74 },
  { re: /7600X/i, name: 'Ryzen 5 7600X', socket: 'AM5', cores: 6, threads: 12, boost: 5.3, tdp: 105, game: 72 },
  { re: /\b7600\b/i, name: 'Ryzen 5 7600', socket: 'AM5', cores: 6, threads: 12, boost: 5.1, tdp: 65, game: 70 },
  { re: /\b8600G\b/i, name: 'Ryzen 5 8600G', socket: 'AM5', cores: 6, threads: 12, boost: 5.0, tdp: 65, game: 60 },
  { re: /5800X3D/i, name: 'Ryzen 7 5800X3D', socket: 'AM4', cores: 8, threads: 16, boost: 4.5, tdp: 105, game: 72, x3d: true, mem: 'DDR4' },
  { re: /5700X3D/i, name: 'Ryzen 7 5700X3D', socket: 'AM4', cores: 8, threads: 16, boost: 4.1, tdp: 105, game: 66, x3d: true, mem: 'DDR4' },
  { re: /5600X?\b/i, name: 'Ryzen 5 5600', socket: 'AM4', cores: 6, threads: 12, boost: 4.4, tdp: 65, game: 55, mem: 'DDR4' },
  { re: /285K/i, name: 'Core Ultra 9 285K', socket: 'LGA1851', cores: 24, threads: 24, boost: 5.7, tdp: 250, game: 82 },
  { re: /265K/i, name: 'Core Ultra 7 265K', socket: 'LGA1851', cores: 20, threads: 20, boost: 5.5, tdp: 250, game: 78 },
  { re: /245K/i, name: 'Core Ultra 5 245K', socket: 'LGA1851', cores: 14, threads: 14, boost: 5.2, tdp: 159, game: 72 },
  { re: /14900K/i, name: 'Core i9-14900K', socket: 'LGA1700', cores: 24, threads: 32, boost: 6.0, tdp: 253, game: 84 },
  { re: /14700K/i, name: 'Core i7-14700K', socket: 'LGA1700', cores: 20, threads: 28, boost: 5.6, tdp: 253, game: 80 },
  { re: /14600K/i, name: 'Core i5-14600K', socket: 'LGA1700', cores: 14, threads: 20, boost: 5.3, tdp: 181, game: 75 },
  { re: /14400F?/i, name: 'Core i5-14400F', socket: 'LGA1700', cores: 10, threads: 16, boost: 4.7, tdp: 148, game: 64 },
  { re: /12400F?/i, name: 'Core i5-12400F', socket: 'LGA1700', cores: 6, threads: 12, boost: 4.4, tdp: 117, game: 58 },
];

// ---------- видеокарты ----------
// perf — индекс (RTX 5070 = 100), tdp — Вт, psu — рекомендуемый БП
export const GPUS = [
  { re: /5090/, name: 'GeForce RTX 5090', vram: 32, tdp: 575, psu: 1000, perf: 230, up: 'DLSS 4 + MFG' },
  { re: /5080/, name: 'GeForce RTX 5080', vram: 16, tdp: 360, psu: 850, perf: 150, up: 'DLSS 4 + MFG' },
  { re: /5070\s?Ti/i, name: 'GeForce RTX 5070 Ti', vram: 16, tdp: 300, psu: 750, perf: 130, up: 'DLSS 4 + MFG' },
  { re: /5070(?!\s?Ti)/i, name: 'GeForce RTX 5070', vram: 12, tdp: 250, psu: 650, perf: 100, up: 'DLSS 4 + MFG' },
  { re: /5060\s?Ti/i, name: 'GeForce RTX 5060 Ti', vram: 16, tdp: 180, psu: 550, perf: 72, up: 'DLSS 4 + MFG' },
  { re: /5060(?!\s?Ti)/i, name: 'GeForce RTX 5060', vram: 8, tdp: 145, psu: 550, perf: 58, up: 'DLSS 4 + MFG' },
  { re: /4090/, name: 'GeForce RTX 4090', vram: 24, tdp: 450, psu: 850, perf: 185, up: 'DLSS 3' },
  { re: /4080/, name: 'GeForce RTX 4080 Super', vram: 16, tdp: 320, psu: 750, perf: 140, up: 'DLSS 3' },
  { re: /4070\s?Ti/i, name: 'GeForce RTX 4070 Ti Super', vram: 16, tdp: 285, psu: 700, perf: 112, up: 'DLSS 3' },
  { re: /4070\s?Super|4070S/i, name: 'GeForce RTX 4070 Super', vram: 12, tdp: 220, psu: 650, perf: 96, up: 'DLSS 3' },
  { re: /4070(?!\s?(Ti|Super|S))/i, name: 'GeForce RTX 4070', vram: 12, tdp: 200, psu: 650, perf: 82, up: 'DLSS 3' },
  { re: /4060\s?Ti/i, name: 'GeForce RTX 4060 Ti', vram: 8, tdp: 160, psu: 550, perf: 62, up: 'DLSS 3' },
  { re: /4060(?!\s?Ti)/i, name: 'GeForce RTX 4060', vram: 8, tdp: 115, psu: 550, perf: 50, up: 'DLSS 3' },
  { re: /3080/, name: 'GeForce RTX 3080', vram: 10, tdp: 320, psu: 750, perf: 80, up: 'DLSS 2' },
  { re: /3070/, name: 'GeForce RTX 3070', vram: 8, tdp: 220, psu: 650, perf: 62, up: 'DLSS 2' },
  { re: /3060/, name: 'GeForce RTX 3060', vram: 12, tdp: 170, psu: 550, perf: 42, up: 'DLSS 2' },
  { re: /9070\s?XT/i, name: 'Radeon RX 9070 XT', vram: 16, tdp: 304, psu: 750, perf: 124, up: 'FSR 4' },
  { re: /9070(?!\s?XT)/i, name: 'Radeon RX 9070', vram: 16, tdp: 220, psu: 650, perf: 110, up: 'FSR 4' },
  { re: /9060\s?XT/i, name: 'Radeon RX 9060 XT', vram: 16, tdp: 160, psu: 550, perf: 70, up: 'FSR 4' },
  { re: /7900\s?XTX/i, name: 'Radeon RX 7900 XTX', vram: 24, tdp: 355, psu: 800, perf: 145, up: 'FSR 3' },
  { re: /7900\s?GRE/i, name: 'Radeon RX 7900 GRE', vram: 16, tdp: 260, psu: 700, perf: 92, up: 'FSR 3' },
  { re: /7800\s?XT/i, name: 'Radeon RX 7800 XT', vram: 16, tdp: 263, psu: 700, perf: 88, up: 'FSR 3' },
  { re: /7700\s?XT/i, name: 'Radeon RX 7700 XT', vram: 12, tdp: 245, psu: 700, perf: 74, up: 'FSR 3' },
  { re: /7600/, name: 'Radeon RX 7600', vram: 8, tdp: 165, psu: 550, perf: 48, up: 'FSR 3' },
];

// ---------- чипсеты ----------
const CHIPSETS = [
  { re: /X870E/i, chip: 'X870E', socket: 'AM5', mem: 'DDR5' },
  { re: /X870/i, chip: 'X870', socket: 'AM5', mem: 'DDR5' },
  { re: /B850/i, chip: 'B850', socket: 'AM5', mem: 'DDR5' },
  { re: /B840/i, chip: 'B840', socket: 'AM5', mem: 'DDR5' },
  { re: /X670E?/i, chip: 'X670', socket: 'AM5', mem: 'DDR5' },
  { re: /B650E?/i, chip: 'B650', socket: 'AM5', mem: 'DDR5' },
  { re: /A620/i, chip: 'A620', socket: 'AM5', mem: 'DDR5' },
  { re: /Z890/i, chip: 'Z890', socket: 'LGA1851', mem: 'DDR5' },
  { re: /B860/i, chip: 'B860', socket: 'LGA1851', mem: 'DDR5' },
  { re: /H810/i, chip: 'H810', socket: 'LGA1851', mem: 'DDR5' },
  { re: /Z790/i, chip: 'Z790', socket: 'LGA1700' },
  { re: /B760/i, chip: 'B760', socket: 'LGA1700' },
  { re: /H610/i, chip: 'H610', socket: 'LGA1700' },
  { re: /B550/i, chip: 'B550', socket: 'AM4', mem: 'DDR4' },
  { re: /X570/i, chip: 'X570', socket: 'AM4', mem: 'DDR4' },
  { re: /A520/i, chip: 'A520', socket: 'AM4', mem: 'DDR4' },
];

const num = (s) => Number(String(s).replace(/[^\d.]/g, ''));

/** Распознаёт характеристики компонента по названию (с Озона или введённому вручную). */
export function detect(slot, text) {
  const t = String(text || '');
  if (!t.trim()) return null;
  switch (slot) {
    case 'cpu': {
      const c = CPUS.find((x) => x.re.test(t));
      return c ? { ...c, re: undefined, mem: c.mem || 'DDR5' } : null;
    }
    case 'gpu': {
      const g = GPUS.find((x) => x.re.test(t));
      if (!g) return null;
      const vramMatch = t.match(/(\d{1,2})\s?(ГБ|GB|Гб|G\b)/i);
      return { ...g, re: undefined, vram: vramMatch ? num(vramMatch[1]) : g.vram };
    }
    case 'motherboard': {
      // первый встретившийся чипсет — у Озона в конце названия бывает лишний «X870E»
      let best = null;
      for (const c of CHIPSETS) {
        const m = t.match(c.re);
        if (m && (best === null || m.index < best.index)) best = { ...c, index: m.index };
      }
      if (!best) return null;
      const mem = /DDR4/i.test(t) ? 'DDR4' : /DDR5/i.test(t) ? 'DDR5' : best.mem || 'DDR5';
      const form = /mini[-\s]?itx|\bITX\b|-I\b/i.test(t)
        ? 'Mini-ITX'
        : /m[-\s]?atx|micro|\b[XBAZH]\d{3}E?M\b|\d{3}M[-\s]/i.test(t)
          ? 'mATX'
          : 'ATX';
      const wifi = /wi-?fi\s?7|WF7|wifi7/i.test(t) ? 'Wi-Fi 7' : /wi-?fi\s?6e/i.test(t) ? 'Wi-Fi 6E' : /wi-?fi|WF/i.test(t) ? 'Wi-Fi' : null;
      return { chip: best.chip, socket: best.socket, mem, form, wifi };
    }
    case 'ram': {
      const kit = t.match(/(\d)\s?[x×х]\s?(\d{1,2})\s?(ГБ|GB|Гб)/i);
      const total = t.match(/(\d{2,3})\s?(ГБ|GB|Гб)/i);
      const speed = t.match(/(\d{4})\s?(МГц|MHz|MT\/s|МТ\/с)/i) || t.match(/DDR5[-\s](\d{4})/i);
      const cl = t.match(/CL\s?(\d{2})/i) || t.match(/C(\d{2})(?=[A-Z]*K)/); // PVXR532G64C32K…
      const type = /DDR4/i.test(t) ? 'DDR4' : 'DDR5';
      const sticks = kit ? num(kit[1]) : 2;
      const per = kit ? num(kit[2]) : total ? num(total[1]) / sticks : null;
      return {
        type,
        sticks,
        size: per ? per * sticks : null,
        speed: speed ? num(speed[1]) : null,
        cl: cl ? num(cl[1]) : null,
        expo: /EXPO|AMD/i.test(t) ? true : /XMP|MPOWER|Intel/i.test(t) ? false : null,
      };
    }
    case 'psu': {
      const w = t.match(/(\d{3,4})\s?(W|Вт|w)\b/) || t.match(/\b(\d{3,4})\s?(GM|GL|GN|G)\b/);
      const cert = (t.match(/(Titanium|Platinum|Gold|Silver|Bronze)/i) || [])[1];
      return {
        watts: w ? num(w[1]) : null,
        cert: cert ? cert[0].toUpperCase() + cert.slice(1).toLowerCase() : null,
        atx3: /ATX\s?3|Gen\.?\s?5|PCIE5|PCIe 5|12V-2x6|12VHPWR/i.test(t),
      };
    }
    case 'ssd': {
      const cap = t.match(/(\d+(?:[.,]\d)?)\s?(ТБ|TB|Тб)/i) || t.match(/(\d{3,4})\s?(ГБ|GB)/i);
      const size = cap ? (/(ТБ|TB|Тб)/i.test(cap[2]) ? num(cap[1].replace(',', '.')) * 1000 : num(cap[1])) : null;
      const gen = (t.match(/PCIe\s?(\d\.\d|\d)/i) || [])[1];
      return { size, nvme: /NVMe|M\.2/i.test(t), gen: gen ? `PCIe ${gen}` : null };
    }
    case 'cooler': {
      const aio = /(AIO|жидкост|СЖО|водян|\b(240|280|360|420)\s?мм?\b|\b(240|280|360|420)\b)/i.test(t);
      return { type: aio ? 'СЖО' : 'Воздушный' };
    }
    case 'case': {
      const form = /mini[-\s]?itx|\bITX\b/i.test(t) ? 'Mini-ITX' : /m[-\s]?atx|micro|mini[-\s]?tower/i.test(t) ? 'mATX' : 'ATX';
      return { form };
    }
    default:
      return null;
  }
}

/** Текст детали (для подсказок). */
export const partText = (p) => [p?.offer?.title, p?.name].filter(Boolean).join(' ');

/** Распознаёт деталь: сначала по выбранному товару с Озона, потом по ручному названию. */
export function detectPart(slot, p) {
  if (!p || p.status === 'none') return null;
  return (p.offer?.title && detect(slot, p.offer.title)) || (p.name && detect(slot, p.name)) || null;
}

export function specsOf(build) {
  const out = {};
  for (const { id } of SLOTS) out[id] = detectPart(id, build.parts[id]);
  return out;
}

// ---------- деньги ----------
export function priceOf(p) {
  if (!p || p.status === 'none') return null;
  if (p.status === 'bought' && Number.isFinite(p.paid)) return p.paid;
  return p.offer?.price ?? (Number.isFinite(p.paid) ? p.paid : null);
}

export function totals(build) {
  let bought = 0, left = 0, unknown = 0, boughtCount = 0, chosen = 0;
  for (const { id } of SLOTS) {
    const p = build.parts[id];
    if (!p || p.status === 'none') continue;
    chosen++;
    const v = priceOf(p);
    if (p.status === 'bought') {
      boughtCount++;
      bought += v || 0;
    } else if (v == null) unknown++;
    else left += v;
  }
  return { bought, left, total: bought + left, unknown, boughtCount, chosen, slots: SLOTS.length };
}

// ---------- питание ----------
export function power(specs) {
  const cpu = specs.cpu?.tdp ?? 0;
  const gpu = specs.gpu?.tdp ?? 0;
  const rest = 75; // плата, память, SSD, вентиляторы
  const typical = Math.round(cpu * 0.85 + gpu + rest);
  const recommended = Math.max(specs.gpu?.psu ?? 0, Math.ceil((typical * 1.4) / 50) * 50);
  return { typical, recommended, rest };
}

// ---------- совместимость ----------
// level: ok | info | warn | error
export function compatibility(build, specs = specsOf(build)) {
  const r = [];
  const { cpu, motherboard: mb, ram, gpu, psu, cooler, case: pcCase } = specs;

  if (cpu && mb) {
    if (cpu.socket !== mb.socket) {
      r.push({ level: 'error', title: 'Сокет не совпадает', text: `${cpu.name} — ${cpu.socket}, а плата на ${mb.chip} — ${mb.socket}. Процессор не встанет.` });
    } else {
      r.push({ level: 'ok', title: `Сокет ${cpu.socket}`, text: `${cpu.name} подходит к плате на ${mb.chip}.` });
    }
  }
  if (cpu && ram && cpu.mem && ram.type !== cpu.mem) {
    r.push({ level: 'error', title: 'Тип памяти', text: `${cpu.name} работает с ${cpu.mem}, а выбрана ${ram.type}.` });
  }
  if (mb && ram) {
    if (mb.mem !== ram.type) r.push({ level: 'error', title: 'Тип памяти', text: `Плата поддерживает ${mb.mem}, а память ${ram.type}.` });
    else r.push({ level: 'ok', title: ram.type, text: 'Память подходит к плате.' });
  }
  if (cpu && ram && cpu.socket === 'AM5' && ram.speed) {
    if (ram.speed > 6400) {
      r.push({ level: 'warn', title: `${ram.speed} МГц на AM5`, text: 'Выше 6400 контроллер уходит в режим 1:2 — обычно медленнее, чем 6000 CL30.' });
    } else if (ram.speed > 6000) {
      r.push({ level: 'info', title: `${ram.speed} МГц — лотерея 1:1`, text: 'Не каждый Ryzen держит 1:1 на этой частоте. Если нестабильно — поставь 6000 вручную.' });
    } else if (ram.speed === 6000 && ram.cl && ram.cl <= 30) {
      r.push({ level: 'ok', title: '6000 CL30', text: 'Оптимум для Ryzen 7000/9000.' });
    }
    if (ram.expo === false) r.push({ level: 'info', title: 'Только XMP', text: 'Нет профиля EXPO. На AM5 XMP обычно включается, но без гарантии.' });
  }
  if (ram?.size && ram.size < 32) r.push({ level: 'info', title: `${ram.size} ГБ ОЗУ`, text: 'Для игр в 2026 году комфортный минимум — 32 ГБ.' });

  const pw = power(specs);
  if (psu?.watts && (cpu || gpu)) {
    if (psu.watts < pw.typical * 1.1) {
      r.push({ level: 'error', title: 'Слабый блок питания', text: `${psu.watts} Вт при нагрузке ~${pw.typical} Вт. Нужно от ${pw.recommended} Вт.` });
    } else if (psu.watts < pw.recommended) {
      r.push({ level: 'warn', title: 'Блок питания впритык', text: `Лучше от ${pw.recommended} Вт (сейчас ${psu.watts} Вт).` });
    } else {
      r.push({ level: 'ok', title: `БП ${psu.watts} Вт`, text: `Нагрузка ~${pw.typical} Вт — запас ${Math.round((1 - pw.typical / psu.watts) * 100)}%.` });
    }
    if (gpu && gpu.tdp >= 250 && !psu.atx3) {
      r.push({ level: 'info', title: 'Разъём 12V-2x6', text: 'Не видно ATX 3.x — может понадобиться переходник для видеокарты.' });
    }
  }
  if (cpu && build.parts.cooler.status === 'none') {
    r.push({ level: 'warn', title: 'Нет кулера', text: `${cpu.name} продаётся без кулера в комплекте (или с простым) — добавь охлаждение.` });
  }
  if (cooler && cpu && cpu.tdp >= 170 && cooler.type !== 'СЖО') {
    r.push({ level: 'info', title: 'Горячий процессор', text: 'Для этого CPU лучше мощная башня или СЖО 280–360 мм.' });
  }
  if (mb && pcCase) {
    const order = { 'Mini-ITX': 0, mATX: 1, ATX: 2 };
    if (order[mb.form] > order[pcCase.form]) {
      r.push({ level: 'error', title: 'Плата не влезет', text: `Плата ${mb.form}, а корпус под ${pcCase.form}.` });
    } else r.push({ level: 'ok', title: `Формат ${mb.form}`, text: `Плата влезает в корпус ${pcCase.form}.` });
  }
  return r;
}

// ---------- игры ----------
// gpu — FPS при 1440p (высокие) на RTX 5070 при упоре в видеокарту
// cpu — FPS при упоре в процессор на 9800X3D; cap — ограничение движка
export const GAMES = [
  { id: 'cs2', name: 'Counter-Strike 2', preset: 'Высокие', gpu: 420, cpu: 620, esport: true },
  { id: 'valorant', name: 'Valorant', preset: 'Высокие', gpu: 650, cpu: 820, esport: true },
  { id: 'fortnite', name: 'Fortnite', preset: 'Эпик, без RT', gpu: 135, cpu: 330 },
  { id: 'apex', name: 'Apex Legends', preset: 'Высокие', gpu: 230, cpu: 300, cap: 300 },
  { id: 'cyberpunk', name: 'Cyberpunk 2077', preset: 'Ультра, без RT', gpu: 92, cpu: 190 },
  { id: 'cyberpunk-rt', name: 'Cyberpunk 2077', preset: 'RT Ультра', gpu: 48, cpu: 150, rt: true },
  { id: 'rdr2', name: 'Red Dead Redemption 2', preset: 'Высокие', gpu: 105, cpu: 200 },
  { id: 'bg3', name: "Baldur's Gate 3", preset: 'Ультра', gpu: 125, cpu: 140 },
  { id: 'wukong', name: 'Black Myth: Wukong', preset: 'Высокие', gpu: 68, cpu: 160 },
  { id: 'eldenring', name: 'Elden Ring', preset: 'Максимум', gpu: 95, cpu: 140, cap: 60 },
];

export const RESOLUTIONS = {
  '1080p': { label: '1080p', gpu: 1.42 },
  '1440p': { label: '1440p', gpu: 1.0 },
  '4k': { label: '4K', gpu: 0.54 },
};

/** Примерная оценка FPS. upscale — DLSS/FSR «Качество». */
export function estimateFps(specs, game, res = '1440p', upscale = false) {
  const cpu = specs.cpu, gpu = specs.gpu;
  if (!cpu || !gpu) return null;
  const r = RESOLUTIONS[res] || RESOLUTIONS['1440p'];
  let up = 1;
  if (upscale) up = res === '1080p' ? 1.2 : res === '4k' ? 1.65 : 1.45;
  // AMD без FSR4 хуже тянет RT
  const rtPenalty = game.rt && /Radeon/.test(gpu.name) ? (/9070|9060/.test(gpu.name) ? 0.8 : 0.55) : 1;
  const ramK = ramFactor(specs.ram, cpu);
  // VRAM: 8 ГБ в тяжёлых играх на 1440p+ проседает
  const vramK = gpu.vram <= 8 && !game.esport && res !== '1080p' ? 0.82 : 1;

  const gpuFps = game.gpu * (gpu.perf / 100) * r.gpu * up * rtPenalty * vramK;
  const cpuFps = game.cpu * (cpu.game / 100) * ramK;
  let fps = Math.min(gpuFps, cpuFps);
  if (game.cap) fps = Math.min(fps, game.cap);
  const limit = game.cap && fps === game.cap ? 'cap' : gpuFps <= cpuFps ? 'gpu' : 'cpu';
  return { fps: Math.round(fps), limit, gpuFps: Math.round(gpuFps), cpuFps: Math.round(cpuFps) };
}

function ramFactor(ram, cpu) {
  if (!ram) return 0.97;
  let k = 1;
  if (ram.type === 'DDR5' && ram.speed) {
    const sens = cpu.x3d ? 0.35 : 1; // X3D мало зависит от памяти
    if (ram.speed < 6000) k -= ((6000 - ram.speed) / 1000) * 0.05 * sens;
    if (ram.cl && ram.cl > 30) k -= ((ram.cl - 30) / 6) * 0.02 * sens;
    if (cpu.socket === 'AM5' && ram.speed > 6400) k -= 0.04 * sens; // режим 1:2
  }
  if (ram.size && ram.size < 32) k -= 0.03;
  return k;
}

export function fpsTier(fps) {
  if (fps == null) return '';
  if (fps >= 144) return 'Ультра-плавно';
  if (fps >= 90) return 'Очень плавно';
  if (fps >= 60) return 'Плавно';
  if (fps >= 40) return 'Играбельно';
  return 'Тяжело';
}

export function formatAmd(v, currency = 'AMD') {
  if (v == null || !Number.isFinite(v)) return '—';
  const sym = { AMD: '֏', RUB: '₽', KZT: '₸', BYN: 'Br' }[currency] || currency;
  return `${Math.round(v).toLocaleString('ru-RU').replace(/,/g, ' ')} ${sym}`;
}
