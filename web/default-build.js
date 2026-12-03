// Стартовая сборка — общая для сервера и фронта (офлайн-режим).
const part = (status, name = '', sku = '') => ({ status, name, sku, paid: null, offer: null });

export const DEFAULT_BUILD = {
  name: 'Мой будущий ПК',
  updatedAt: null,
  parts: {
    cpu: part('planned', 'AMD Ryzen 7 9800X3D'),
    cooler: part('none'),
    motherboard: part('planned', 'Gigabyte X870M Aorus Elite WiFi7', '3117051557'),
    ram: part('planned', 'Silicon Power XPOWER Zenith 6000 CL30 2×16 ГБ', '1637461565'),
    gpu: part('planned', 'NVIDIA GeForce RTX 5070 12 ГБ'),
    ssd: part('none'),
    psu: part('planned', 'Formula FV-850GM 850W Gold', '3602760079'),
    case: part('none'),
  },
};
