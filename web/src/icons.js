/**
 * Minimal stroke icon set ported from Hearth's icons.js.
 */

const PATHS = {
  message:
    'M21 11.5a8.4 8.4 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.4 8.4 0 0 1-3.8-.9L3 21l1.9-5.7a8.4 8.4 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.4 8.4 0 0 1 3.8-.9h.5a8.5 8.5 0 0 1 8 8z',
  book: 'M12 7v14m0-14C9 4 6 3 2 4v15c4-1 7 0 10 2 3-2 6-3 10-2V4c-4-1-7 0-10 3Z',
  bell: 'M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21a2 2 0 0 0 4 0',
  clock: 'M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0ZM12 6v6l4 2',
  route:
    'M6 3v12m12-6v12M3 6l3-3 3 3m6 12 3 3 3-3M6 15a3 3 0 0 0 3 3h2m7-9a3 3 0 0 0-3-3h-2',
  menu: 'M4 6h16M4 12h16M4 18h16',
  x: 'm18 6-12 12M6 6l12 12',
  send: 'M12 19V5M5 12l7-7 7 7',
  sparkle:
    'M12 2l2.5 7.5L22 12l-7.5 2.5L12 22l-2.5-7.5L2 12l7.5-2.5z',
  shield:
    'M12 22s7-3 7-10V5l-7-3-7 3v7c0 7 7 10 7 10Zm-3-10 2 2 4-4',
  cloud: 'M7 17h10a4 4 0 1 0-.7-7.9 5.2 5.2 0 0 0-10 2A3 3 0 0 0 7 17Z',
  refresh:
    'M20 7a9 9 0 0 0-15-1L3 9m0-5v5h5m-4 8a9 9 0 0 0 15 1l2-3m0 5v-5h-5',
  history: 'M3 12a9 9 0 1 1 2.6 6.4M3 12V6m0 6h6m3-5v5l3 2',
  plus: 'M12 5v14M5 12h14',
  activity: 'M3 17l5-6 4 3 7-8m-4 0h4v4',
  chevron: 'm6 9 6 6 6-6',
};

export function createIcon(name, size = 20) {
  const ns = 'http://www.w3.org/2000/svg';
  const svg = document.createElementNS(ns, 'svg');
  svg.setAttribute('viewBox', '0 0 24 24');
  svg.setAttribute('width', String(size));
  svg.setAttribute('height', String(size));
  svg.setAttribute('fill', 'none');
  svg.setAttribute('stroke', 'currentColor');
  svg.setAttribute('stroke-width', '1.75');
  svg.setAttribute('stroke-linecap', 'round');
  svg.setAttribute('stroke-linejoin', 'round');
  svg.setAttribute('aria-hidden', 'true');
  svg.setAttribute('focusable', 'false');
  svg.setAttribute('class', 'line-icon');

  const path = document.createElementNS(ns, 'path');
  path.setAttribute('d', PATHS[name] || PATHS.sparkle);
  svg.append(path);
  return svg;
}

export function iconMarkup(name, size = 18) {
  const d = PATHS[name] || PATHS.sparkle;
  return `<svg viewBox="0 0 24 24" width="${size}" height="${size}" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false" class="line-icon"><path d="${d}"/></svg>`;
}

export function mountIcons(root = document) {
  for (const el of root.querySelectorAll('[data-icon]')) {
    const size = Number(el.dataset.iconSize) || 20;
    el.replaceWith(createIcon(el.dataset.icon, size));
  }
}
