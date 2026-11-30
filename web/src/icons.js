/**
 * Minimal stroke icon set ported from Hearth's icons.js.
 */

const PATHS = {
  home: 'm3 10 9-7 9 7v10a1 1 0 0 1-1 1h-6v-7h-4v7H4a1 1 0 0 1-1-1Z',
  message:
    'M21 11.5a8.4 8.4 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.4 8.4 0 0 1-3.8-.9L3 21l1.9-5.7a8.4 8.4 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.4 8.4 0 0 1 3.8-.9h.5a8.5 8.5 0 0 1 8 8z',
  book: 'M12 7v14m0-14C9 4 6 3 2 4v15c4-1 7 0 10 2 3-2 6-3 10-2V4c-4-1-7 0-10 3Z',
  bell: 'M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21a2 2 0 0 0 4 0',
  clock: 'M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0ZM12 6v6l4 2',
  route:
    'M6 3v12m12-6v12M3 6l3-3 3 3m6 12 3 3 3-3M6 15a3 3 0 0 0 3 3h2m7-9a3 3 0 0 0-3-3h-2',
  inbox:
    'M22 12h-6l-2 3h-4l-2-3H2m3-8h14l3 8v6a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2v-6z',
  files:
    'M14.5 2H8a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7.5ZM14 2v6h6M4 6v14a2 2 0 0 0 2 2h12',
  skill:
    'M8 3h11a1 1 0 0 1 1 1v16H8a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3Zm0 17a2 2 0 0 1 0-4h12M9 8h7m-7 4h5',
  bookmark: 'M6 3h12v18l-6-4-6 4z',
  settings:
    'M12 8.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7ZM10 3h4l.6 2.6 1.6.9 2.6-.8 2 3.4-1.9 1.8v2.2l1.9 1.8-2 3.4-2.6-.8-1.6.9L14 21h-4l-.6-2.6-1.6-.9-2.6.8-2-3.4 1.9-1.8v-2.2L3.2 9.1l2-3.4 2.6.8 1.6-.9Z',
  menu: 'M4 6h16M4 12h16M4 18h16',
  x: 'm18 6-12 12M6 6l12 12',
  send: 'M12 19V5M5 12l7-7 7 7',
  sparkle: 'M12 2l2.5 7.5L22 12l-7.5 2.5L12 22l-2.5-7.5L2 12l7.5-2.5z',
  shield: 'M12 22s7-3 7-10V5l-7-3-7 3v7c0 7 7 10 7 10Zm-3-10 2 2 4-4',
  cloud: 'M7 17h10a4 4 0 1 0-.7-7.9 5.2 5.2 0 0 0-10 2A3 3 0 0 0 7 17Z',
  'cloud-rain':
    'M7 15h10a4 4 0 1 0-.7-7.9 5.2 5.2 0 0 0-10 2A3 3 0 0 0 7 15Zm1 4-1 2m5-2-1 2m5-2-1 2',
  snowflake:
    'M12 2v20M2 12h20m-3.5-6.5-13 13m0-13 13 13',
  zap: 'M13 2 3 14h9l-1 8 10-12h-9l1-8Z',
  sun: 'M12 16a4 4 0 1 0 0-8 4 4 0 0 0 0 8ZM12 2v2m0 16v2M4.9 4.9l1.4 1.4m11.4 11.4 1.4 1.4M2 12h2m16 0h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4',
  map: 'M3 6l6-3 6 3 6-3v15l-6 3-6-3-6 3V6Zm6-3v15m6-12v15',
  utensils:
    'M4 3v7a3 3 0 0 0 6 0V3M7 3v18M16 3v18m0-12h4V5a2 2 0 0 0-4 0Z',
  heart:
    'M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1-1.1a5.5 5.5 0 0 0-7.8 7.8l1 1.1L12 21.3l7.8-7.8 1-1.1a5.5 5.5 0 0 0 0-7.8Z',
  moon: 'M20 15a8.5 8.5 0 0 1-11-11A8.5 8.5 0 1 0 20 15Z',
  more: 'M5 12a.85.85 0 1 0 0-.01M12 12a.85.85 0 1 0 0-.01M19 12a.85.85 0 1 0 0-.01',
  search: 'M17.5 10.5a7 7 0 1 1-14 0 7 7 0 0 1 14 0Zm-2 5L21 21',
  paperclip:
    'm21.4 11.6-8.5 8.5a6 6 0 0 1-8.5-8.5l9.2-9.2a4 4 0 0 1 5.7 5.7l-9.2 9.2a2 2 0 0 1-2.8-2.8l8.5-8.5',
  mic: 'M9 6a3 3 0 1 1 6 0v6a3 3 0 1 1-6 0ZM5 10v2a7 7 0 1 0 14 0v-2m-7 9v3',
  copy: 'M8 10a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H10a2 2 0 0 1-2-2ZM4 16H3a1 1 0 0 1-1-1V4a2 2 0 0 1 2-2h11a1 1 0 0 1 1 1v1',
  retry: 'M3 12a9 9 0 1 1 2 5.7M3 12V5m0 7h7',
  repeat: 'm17 2 4 4-4 4M3 11v-1a4 4 0 0 1 4-4h14M7 22l-4-4 4-4m14-1v1a4 4 0 0 1-4 4H3',
  'thumbs-up':
    'M7 22H4a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2h3m0 11V11l5-9a3 3 0 0 1 3 3l-1 5h5a2 2 0 0 1 2 2.4l-1.5 7A3 3 0 0 1 16.6 22Z',
  check: 'm5 12 4 4L19 6',
  grid: 'M3 3h7v7H3Zm11 0h7v7h-7ZM3 14h7v7H3Zm11 0h7v7h-7Z',
  refresh:
    'M20 7a9 9 0 0 0-15-1L3 9m0-5v5h5m-4 8a9 9 0 0 0 15 1l2-3m0 5v-5h-5',
  history: 'M3 12a9 9 0 1 1 2.6 6.4M3 12V6m0 6h6m3-5v5l3 2',
  plus: 'M12 5v14M5 12h14',
  activity: 'M3 17l5-6 4 3 7-8m-4 0h4v4',
  chevron: 'm6 9 6 6 6-6',
  'arrow-left': 'M19 12H5m7 7-7-7 7-7',
  external:
    'M13 3h8v8m0-8-9 9m7 1v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h6',
  globe:
    'M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20ZM2 12h20M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10Z',
  mail: 'M4 5h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2Zm18 2-10 6L2 7',
  play: 'M8 5v14l11-7-11-7Z',
  edit: 'm13 5 6 6M4 20l1-5L16 4a2 2 0 0 1 3 0l1 1a2 2 0 0 1 0 3L9 19l-5 1Z',
  trash: 'M4 7h16m-14 0 1 13h10l1-13M9 7V4h6v3',
  pin: 'M20 10c0 5-8 11-8 11S4 15 4 10a8 8 0 1 1 16 0Zm-8 3a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z',
  user: 'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8ZM4 21v-2a5 5 0 0 1 5-5h6a5 5 0 0 1 5 5v2',
  people:
    'M16 21v-2a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v2m18 0v-2a4 4 0 0 0-3-4m-8-3a4 4 0 1 0 0-8 4 4 0 0 0 0 8Zm7-8a4 4 0 0 1 0 8',
  list: 'M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01',
};

function resolvePathAttrs(name) {
  if (name === 'thumbs-down') {
    return {
      d: PATHS['thumbs-up'],
      transform: 'translate(0 24) scale(1 -1)',
    };
  }
  return {
    d: PATHS[name] || PATHS.sparkle,
  };
}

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
  for (const [k, v] of Object.entries(resolvePathAttrs(name))) {
    path.setAttribute(k, v);
  }
  svg.append(path);
  return svg;
}

export function iconMarkup(name, size = 18) {
  const attrs = resolvePathAttrs(name);
  const transformAttr = attrs.transform ? ` transform="${attrs.transform}"` : '';
  return `<svg viewBox="0 0 24 24" width="${size}" height="${size}" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false" class="line-icon"><path d="${attrs.d}"${transformAttr}/></svg>`;
}

export function mountIcons(root = document) {
  for (const el of root.querySelectorAll('[data-icon]')) {
    const size = Number(el.dataset.iconSize) || 20;
    el.replaceWith(createIcon(el.dataset.icon, size));
  }
}
