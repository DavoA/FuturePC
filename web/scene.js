// 2.5D-сцена корпуса на CSS 3D: каждый компонент — параллелепипед из 6 граней.
// Без WebGL и библиотек: вращение мышью/пальцем, разборка, анимация сборки.

// Координаты в px. Ось X — поперёк корпуса (плата у правой стенки),
// Y — вниз, Z — к передней панели. Центр корпуса = 0,0,0.
const CASE = { w: 230, h: 450, d: 470 };

// Каждая деталь: набор боксов + вектор разлёта при «разборке».
const LAYOUT = {
  case: { explode: [0, 0, 0], boxes: [{ w: CASE.w, h: CASE.h, d: CASE.d, x: 0, y: 0, z: 0, kind: 'shell' }] },
  motherboard: { explode: [140, 0, 0], boxes: [{ w: 6, h: 300, d: 290, x: 108, y: -55, z: -40, kind: 'pcb' }] },
  cpu: { explode: [-40, -150, 0], boxes: [{ w: 8, h: 48, d: 48, x: 100, y: -125, z: -55, kind: 'chip' }] },
  cooler: {
    explode: [-190, -60, 0],
    boxes: [
      { w: 92, h: 118, d: 46, x: 48, y: -125, z: -55, kind: 'fins' },
      { w: 92, h: 118, d: 10, x: 48, y: -125, z: -25, kind: 'fan' },
    ],
  },
  ram: {
    explode: [-120, -120, 60],
    boxes: [
      { w: 34, h: 116, d: 6, x: 88, y: -122, z: 12, kind: 'stick' },
      { w: 34, h: 116, d: 6, x: 88, y: -122, z: 26, kind: 'stick' },
    ],
  },
  gpu: {
    explode: [-200, 60, 30],
    boxes: [
      { w: 118, h: 52, d: 300, x: 44, y: 22, z: -20, kind: 'gpu' },
      { w: 118, h: 4, d: 300, x: 44, y: 50, z: -20, kind: 'fans' },
    ],
  },
  ssd: { explode: [-120, 20, 140], boxes: [{ w: 5, h: 22, d: 80, x: 103, y: -42, z: 70, kind: 'm2' }] },
  psu: { explode: [-60, 160, -60], boxes: [{ w: 150, h: 84, d: 170, x: 22, y: 176, z: -128, kind: 'psu' }] },
};

const FACES = [
  ['front', (b) => [b.w, b.h, `translateZ(${b.d / 2}px)`]],
  ['back', (b) => [b.w, b.h, `rotateY(180deg) translateZ(${b.d / 2}px)`]],
  ['right', (b) => [b.d, b.h, `rotateY(90deg) translateZ(${b.w / 2}px)`]],
  ['left', (b) => [b.d, b.h, `rotateY(-90deg) translateZ(${b.w / 2}px)`]],
  ['top', (b) => [b.w, b.d, `rotateX(90deg) translateZ(${b.h / 2}px)`]],
  ['bottom', (b) => [b.w, b.d, `rotateX(-90deg) translateZ(${b.h / 2}px)`]],
];

function makeBox(b) {
  const box = document.createElement('div');
  box.className = `box kind-${b.kind}`;
  box.style.transform = `translate3d(${b.x}px, ${b.y}px, ${b.z}px)`;
  for (const [name, fn] of FACES) {
    const [w, h, t] = fn(b);
    const f = document.createElement('div');
    f.className = `face face-${name}`;
    f.style.width = `${w}px`;
    f.style.height = `${h}px`;
    f.style.marginLeft = `${-w / 2}px`;
    f.style.marginTop = `${-h / 2}px`;
    f.style.transform = t;
    box.appendChild(f);
  }
  return box;
}

export function createScene(root, { onSelect, onHover }) {
  root.innerHTML = '';
  const stage = document.createElement('div');
  stage.className = 'stage';
  const world = document.createElement('div');
  world.className = 'world';
  stage.appendChild(world);
  root.appendChild(stage);

  const floor = document.createElement('div');
  floor.className = 'floor';
  world.appendChild(floor);

  const parts = {};
  let order = 0;
  for (const [id, def] of Object.entries(LAYOUT)) {
    const part = document.createElement('div');
    part.className = 'part';
    part.dataset.part = id;
    part.style.setProperty('--ex', def.explode[0]);
    part.style.setProperty('--ey', def.explode[1]);
    part.style.setProperty('--ez', def.explode[2]);
    part.style.setProperty('--delay', `${id === 'case' ? 0 : 120 + order++ * 110}ms`);
    const inner = document.createElement('div');
    inner.className = 'part-inner';
    def.boxes.forEach((b) => inner.appendChild(makeBox(b)));
    part.appendChild(inner);
    world.appendChild(part);
    parts[id] = part;

    if (id !== 'case') {
      part.addEventListener('pointerenter', (e) => onHover?.(id, e));
      part.addEventListener('pointermove', (e) => onHover?.(id, e));
      part.addEventListener('pointerleave', () => onHover?.(null));
    }
    part.addEventListener('click', (e) => {
      if (dragMoved) return;
      e.stopPropagation();
      onSelect?.(id);
    });
  }

  // ---------- вращение ----------
  let ry = 38, rx = -20, targetRy = ry, targetRx = rx;
  let dragging = false, dragMoved = false, lastX = 0, lastY = 0, idleSince = performance.now();
  let zoom = 1;

  stage.addEventListener('pointerdown', (e) => {
    dragging = true;
    dragMoved = false;
    lastX = e.clientX;
    lastY = e.clientY;
  });
  window.addEventListener('pointermove', (e) => {
    if (!dragging) return;
    const dx = e.clientX - lastX, dy = e.clientY - lastY;
    if (Math.abs(dx) + Math.abs(dy) > 3) dragMoved = true;
    targetRy += dx * 0.4;
    targetRx = Math.max(-60, Math.min(15, targetRx - dy * 0.3));
    lastX = e.clientX;
    lastY = e.clientY;
    idleSince = performance.now();
  });
  const end = () => {
    dragging = false;
    idleSince = performance.now();
    setTimeout(() => (dragMoved = false), 0);
  };
  window.addEventListener('pointerup', end);
  window.addEventListener('pointercancel', end);
  stage.addEventListener('click', () => !dragMoved && onSelect?.(null));
  stage.addEventListener('wheel', (e) => {
    e.preventDefault();
    zoom = Math.max(0.6, Math.min(1.6, zoom - e.deltaY * 0.001));
  }, { passive: false });

  const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  let t0 = performance.now();
  let curFit = Math.min(1, root.clientWidth / 620, root.clientHeight / 700);
  function tick(now) {
    // лёгкое покачивание, когда пользователь ничего не трогает
    if (!dragging && !reduce && now - idleSince > 2500) {
      targetRy += Math.sin((now - t0) / 4000) * 0.06;
    }
    ry += (targetRy - ry) * 0.12;
    rx += (targetRx - rx) * 0.12;
    const fit = Math.min(1, root.clientWidth / 620, root.clientHeight / 700) * (root.classList.contains('exploded') ? 0.85 : 1);
    curFit += (fit - curFit) * 0.1;
    world.style.transform = `scale(${(curFit * zoom).toFixed(3)}) rotateX(${rx.toFixed(2)}deg) rotateY(${ry.toFixed(2)}deg)`;
    requestAnimationFrame(tick);
  }
  requestAnimationFrame(tick);

  // ---------- публичное API ----------
  return {
    update(build, selected) {
      for (const [id, el] of Object.entries(parts)) {
        const st = build.parts[id]?.status || 'none';
        if (el.dataset.status && el.dataset.status !== st) {
          el.classList.remove('pop');
          void el.offsetWidth;
          el.classList.add('pop');
        }
        el.dataset.status = st;
        el.classList.toggle('selected', selected === id);
      }
      root.classList.toggle('has-selection', !!selected);
    },
    assemble() {
      root.classList.add('intro');
      requestAnimationFrame(() => requestAnimationFrame(() => root.classList.remove('intro')));
    },
    setExploded(on) {
      root.classList.toggle('exploded', on);
    },
    view(name) {
      const v = { iso: [38, -20], side: [90, -4], front: [0, -8], top: [30, -58] }[name];
      if (v) [targetRy, targetRx] = v;
      idleSince = performance.now() + 4000;
    },
    focus(id) {
      const el = parts[id];
      if (!el) return;
      el.classList.remove('ping');
      void el.offsetWidth;
      el.classList.add('ping');
    },
  };
}
