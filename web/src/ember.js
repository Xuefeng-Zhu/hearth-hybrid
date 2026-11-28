/**
 * Self-contained Ember mascot SVG ported from Hearth's avatar.js.
 * Uses Hearth's --ember-* CSS tokens and supports pose animations via data-pose.
 */

const EMBER_SHAPE = `
  <path d="M77 161C55 147 48 128 53 110c5-19 25-30 34-48 6-11 6-20 4-28 35 13 40 44 39 53
    11-4 16-12 18-20 20 16 32 38 29 60-3 29-29 46-62 46-15 0-29-4-38-12Z" fill="$body"/>
  <path d="M84 146c-16-23 7-32 17-53 2 13 14 20 27 26 13 7 17 19 12 29-8 18-42 21-56-2Z"
    fill="$light" opacity=".62"/>
  <path class="mascot-rim" d="M64 103c7-13 25-25 31-38m57 21c8 11 12 21 12 32"/>
  <circle cx="76" cy="120" r="2" fill="#fff7d6" opacity=".58"/>`;

const POSE_LABELS = {
  idle: 'Ready',
  listening: 'Listening',
  thinking: 'Thinking',
  working: 'Working',
  speaking: 'Replying',
  happy: 'Done',
  concerned: 'Needs attention',
  sleeping: 'Resting',
  remembering: 'Remembering',
};

let instanceCount = 0;

const eye = (x) => `<ellipse cx="${x}" cy="119" rx="4.2" ry="5.1"/>`;
const spark = (x, y) =>
  `<path d="M${x} ${y - 8}q0 8 8 8-8 0-8 8 0-8-8-8 8 0 8-8Z"/>`;

function emberSvgMarkup() {
  const id = `ember-${++instanceCount}`;
  const shape = EMBER_SHAPE.replaceAll('$body', `url(#${id}-body)`).replaceAll(
    '$light',
    `url(#${id}-light)`
  );
  return `<svg viewBox="0 0 230 215" xmlns="http://www.w3.org/2000/svg" focusable="false">
    <defs>
      <linearGradient id="${id}-body" x2=".28" y2="1" gradientUnits="objectBoundingBox">
        <stop class="mascot-top"/><stop offset=".52" class="mascot-color"/><stop offset="1" class="mascot-base"/>
      </linearGradient>
      <linearGradient id="${id}-light" x1="0" y1="1" x2=".4" y2="0">
        <stop stop-color="#fff3d0"/><stop offset="1" stop-color="#fff3d0" stop-opacity="0"/>
      </linearGradient>
      <radialGradient id="${id}-glow">
        <stop class="mascot-color" stop-opacity=".37"/>
        <stop offset="1" class="mascot-color" stop-opacity="0"/>
      </radialGradient>
    </defs>
    <ellipse class="mascot-glow" cx="114" cy="126" rx="111" ry="85" fill="url(#${id}-glow)"/>
    <ellipse class="mascot-shadow" cx="115" cy="177" rx="51" ry="7"/>
    <g class="mascot-body">${shape}
      <g class="mascot-face">
        <ellipse cx="87" cy="132" rx="7" ry="3.4" class="mascot-cheek"/>
        <ellipse cx="141" cy="132" rx="7" ry="3.4" class="mascot-cheek"/>
        <g class="mascot-eyes">${eye(97)}${eye(131)}</g>
        <path class="mascot-shut" d="M92 119q5 5 10 0m24 0q5 5 10 0"/>
        <path class="mascot-brows" d="M91 112l10-6m26 0 10 6"/>
        <path class="mascot-smile" d="M108 130q6 6 12 0"/>
        <path class="mascot-frown" d="M108 135q6-7 12 0"/>
        <ellipse class="mascot-talk" cx="114" cy="132" rx="6" ry="10"/>
      </g>
      <g class="mascot-prop mascot-laptop">
        <rect x="85" y="141" width="60" height="34" rx="4" fill="#50344e" stroke="#fff2e5" stroke-width="2"/>
        <path d="M78 176h74l-4 5H82Z" fill="#805a76"/>
        <path d="M112 162l4-7 4 7Z" fill="#ffc291"/>
        <circle class="mascot-hand mascot-hand-left" cx="83" cy="160" r="5.5"/>
        <circle class="mascot-hand mascot-hand-right" cx="147" cy="160" r="5.5"/>
      </g>
      <g class="mascot-prop mascot-note" transform="rotate(13 150 151)">
        <path d="M135 132h25l10 10v28h-35Z" fill="#fff5d7" stroke="#957155" stroke-width="1.5" stroke-linejoin="round"/>
        <path d="M160 132v10h10m-28 7h19m-19 7h13" fill="none" stroke="#957155" stroke-width="1.5" stroke-linecap="round"/>
        <circle class="mascot-hand" cx="137" cy="160" r="5"/>
      </g>
    </g>
    <g class="mascot-prop mascot-puffs">
      <circle cx="148" cy="59" r="3.5"/><circle cx="164" cy="47" r="5"/><circle cx="185" cy="38" r="7"/>
    </g>
    <g class="mascot-prop mascot-stars">${spark(47, 92)}${spark(179, 69)}${spark(191, 124)}</g>
    <text class="mascot-prop mascot-zzz" x="141" y="61" rotate="-8" fill="#765a7b">z z Z</text>
  </svg>`;
}

export function createEmberMascot(pose = 'idle') {
  const el = document.createElement('span');
  el.className = 'mascot';
  el.setAttribute('aria-hidden', 'true');
  el.dataset.look = 'ember';
  el.dataset.pose = pose;
  el.innerHTML = emberSvgMarkup();
  return el;
}

export function setEmberPose(el, { pose = 'idle', mouth = 0, gaze = 0 } = {}) {
  if (!el) return;
  if (el.dataset.pose !== pose) el.dataset.pose = pose;
  const opening = mouth.toFixed(2);
  const direction = `${(gaze * 6).toFixed(1)}px`;
  if (el.style.getPropertyValue('--mouth') !== opening) {
    el.style.setProperty('--mouth', opening);
  }
  if (el.style.getPropertyValue('--gaze') !== direction) {
    el.style.setProperty('--gaze', direction);
  }
}

export function emberPoseLabel(pose, detail = '') {
  const base = POSE_LABELS[pose] || POSE_LABELS.idle;
  return detail ? `${base} · ${detail}` : base;
}
