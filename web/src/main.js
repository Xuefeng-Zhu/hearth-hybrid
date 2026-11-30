import {
  getFirebaseContext,
  checkOnDeviceAvailability,
  isFirebaseConfigured,
  syncCloudModelTools,
} from './firebase.js';
import { runAssistant } from './assistant.js';
import { spriteApi } from './api.js';
import { isSafeHttpUrl } from './tools.js';
import {
  DEFAULT_WEATHER_LOCATION,
  wmoCodeToText,
  wmoCodeToIcon,
  formatRepeatLabel,
  getUpcomingReminders,
  inferArtifactKind,
  inferArtifactTitle,
  canSaveReplyAsArtifact,
  formatRelativeTime,
  buildRedactedEmailPrompt,
} from './hearth-helpers.js';
import { createEmberMascot, setEmberPose } from './ember.js';
import { mountIcons, iconMarkup, createIcon } from './icons.js';
import { renderMarkdown } from './markdown.js';
import {
  loadSettings,
  saveSettings,
  geocodeCity,
  filterToolsStatus,
  getRegisteredDeviceLabel,
  normalizeFeedTopics,
} from './settings.js';
import { createThreadsController } from './threads.js';
import { buildApprovalCard } from './approvals.js';
import {
  mountListSearchBar,
  filterReminders,
  filterInboxMessages,
  filterSkills,
  shouldFocusSearchOnSlash,
  groupMemoryByKind,
  normalizeMemoryKind,
} from './list-search.js';
import { createGoalsFeedController } from './goals-feed.js';

const PRIVATE_MEMORY_KEY = 'hearth_hybrid_private_memory_v1';

const VIEW_TITLES = {
  home: 'Home',
  chat: 'Chat',
  inbox: 'Inbox',
  reminders: 'Reminders',
  memory: 'Memory',
  timeline: 'Timeline',
  skills: 'Skills',
  artifacts: 'Artifacts',
  settings: 'Settings',
};

const MORE_VIEWS = new Set(['memory', 'timeline', 'skills', 'artifacts', 'settings']);

// --- Local state ---
let currentView = 'home';
let appSettings = loadSettings();
let syncedMemory = [];
let privateMemory = loadPrivateMemory();
let remindersData = [];
let reminderRunsData = [];
let reminderRunsUnavailable = false;
const reminderRunsById = new Map();
let skillsData = [];
let editingSkill = null;
let artifactsData = [];
let selectedArtifactId = null;
let openInboxReplyId = null;

let weatherState = {
  loading: false,
  data: null,
  locationLabel:
    appSettings.weatherMode === 'city' && appSettings.city
      ? appSettings.city
      : DEFAULT_WEATHER_LOCATION.label,
  coords:
    appSettings.weatherMode === 'city' && appSettings.lat !== null && appSettings.lon !== null
      ? { lat: appSettings.lat, lon: appSettings.lon }
      : { lat: DEFAULT_WEATHER_LOCATION.lat, lon: DEFAULT_WEATHER_LOCATION.lon },
  error: null,
};
let cachedGeoCoords = null;

let inboxState = {
  loading: false,
  address: null,
  messages: [],
  disabled: false,
  error: null,
  selectedId: null,
  readerLoading: false,
};
const inboxDetailCache = new Map();

let latestRemoteRoutingStats = null;
let spriteOnline = false;
let toolsStatus = null;
let hasLoadedToolsOnce = false;
let isSending = false;
let poseResetTimer = null;
let toastDismissTimer = null;
let onDeviceState = {
  available: false,
  status: 'checking',
  hint: 'Enable chrome://flags → "Gemma 4 for Built-in AI" (Chrome desktop ≥139) and restart Chrome.',
};

const localStats = {
  total_requests: 0,
  by_actual_side: {
    on_device: 0,
    cloud: 0,
    redacted_cloud: 0,
    offline_fallback: 0,
  },
  tokens_kept_local: 0,
  tokens_sent_cloud: 0,
  total_latency_ms: 0,
};

// --- DOM elements ---
const viewTitle = document.getElementById('view-title');
const openMenuBtn = document.getElementById('open-menu');
const workspaceDrawer = document.getElementById('workspace-drawer');
const openMoreBtn = document.getElementById('open-more-btn');
const moreSheet = document.getElementById('more-sheet');
const sidebarModeLabel = document.getElementById('sidebar-mode-label');
const drawerModeLabel = document.getElementById('drawer-mode-label');
const moreModeLabel = document.getElementById('more-mode-label');
const openSettingsBtn = document.getElementById('open-settings-btn');
const drawerSettingsBtn = document.getElementById('drawer-settings-btn');
const moreSettingsBtn = document.getElementById('more-settings-btn');
const settingsRoutingSelect = document.getElementById('settings-routing-mode');
const settingsRoutingExplanation = document.getElementById('settings-routing-explanation');
const settingsNanoStatus = document.getElementById('settings-nano-status');
const settingsSpriteStatus = document.getElementById('settings-sprite-status');
const settingsSpriteDeviceRow = document.getElementById('settings-sprite-device-row');
const settingsSpriteDevice = document.getElementById('settings-sprite-device');
const settingsNanoHint = document.getElementById('settings-nano-hint');
const settingsWeatherForm = document.getElementById('settings-weather-form');
const weatherModeLocationRadio = document.getElementById('weather-mode-location');
const weatherModeCityRadio = document.getElementById('weather-mode-city');
const settingsWeatherCityInput = document.getElementById('settings-weather-city');
const settingsWeatherSaveBtn = document.getElementById('settings-weather-save');
const settingsWeatherResolved = document.getElementById('settings-weather-resolved');
const settingsWeatherError = document.getElementById('settings-weather-error');
const settingsShowEmailCheckbox = document.getElementById('settings-show-email');
const settingsFeedForm = document.getElementById('settings-feed-form');
const settingsFeedTopicsInput = document.getElementById('settings-feed-topics');
const settingsFeedSaved = document.getElementById('settings-feed-saved');
const sidebarThreadsEl = document.getElementById('sidebar-threads');
const drawerThreadsEl = document.getElementById('drawer-threads');
const threadTitleEl = document.getElementById('thread-title');

const onDeviceChip = document.getElementById('on-device-chip');
const onDeviceLabel = document.getElementById('on-device-label');
const onDeviceHint = document.getElementById('on-device-hint');
const onDeviceHintText = document.getElementById('on-device-hint-text');
const dismissHintBtn = document.getElementById('dismiss-hint-btn');
const configBanner = document.getElementById('config-banner');

const offlinePill = document.getElementById('offline-pill');
const offlineLabel = document.getElementById('offline-label');
const spritePill = document.getElementById('sprite-pill');
const spriteLabel = document.getElementById('sprite-label');

const homeDateFull = document.getElementById('home-date-full');
const homeRefreshBtn = document.getElementById('home-refresh-btn');
const homeGrid = document.getElementById('home-grid');

const chatView = document.getElementById('tab-chat');
const chatScroll = document.getElementById('chat-scroll');
const chatMessages = document.getElementById('chat-messages');
const chatForm = document.getElementById('chat-form');
const chatInput = document.getElementById('chat-input');
const sendBtn = document.getElementById('send-btn');
const keepOnDeviceToggle = document.getElementById('keep-on-device-toggle');
const routePreview = document.getElementById('route-preview');
const avatarHeaderSlot = document.getElementById('avatar-header');
const welcomeEmberSlot = document.getElementById('welcome-ember');
const avatarCaption = document.getElementById('avatar-caption');
const threadActivity = document.getElementById('thread-activity');

const openChatSearchBtn = document.getElementById('open-chat-search');
const chatFindBar = document.getElementById('chat-find');
const chatSearchInput = document.getElementById('chat-search-input');
const chatSearchCount = document.getElementById('chat-search-count');
const closeChatSearchBtn = document.getElementById('close-chat-search');

const memoryForm = document.getElementById('memory-form');
const memKey = document.getElementById('mem-key');
const memKind = document.getElementById('mem-kind');
const memTags = document.getElementById('mem-tags');
const memValue = document.getElementById('mem-value');
const memPrivate = document.getElementById('mem-private');
const memoryList = document.getElementById('memory-list');

const reminderForm = document.getElementById('reminder-form');
const remTitle = document.getElementById('rem-title');
const remBody = document.getElementById('rem-body');
const remDue = document.getElementById('rem-due');
const remRepeat = document.getElementById('rem-repeat');
const remindersSearchEl = document.getElementById('reminders-search');
const remindersList = document.getElementById('reminders-list');
const remindersHistoryEl = document.getElementById('reminders-history');

const inboxAddressPill = document.getElementById('inbox-address-pill');
const refreshInboxBtn = document.getElementById('refresh-inbox-btn');
const inboxSearchEl = document.getElementById('inbox-search');
const inboxStateEl = document.getElementById('inbox-state');
const inboxWorkspace = document.getElementById('inbox-workspace');
const inboxListEl = document.getElementById('inbox-list');
const inboxReaderEl = document.getElementById('inbox-reader');

const timelineList = document.getElementById('timeline-list');
const refreshTimelineBtn = document.getElementById('refresh-timeline-btn');

const newSkillBtn = document.getElementById('new-skill-btn');
const skillFormWrap = document.getElementById('skill-form-wrap');
const skillsSearchEl = document.getElementById('skills-search');
const skillsGrid = document.getElementById('skills-grid');
const refreshSkillsBtn = document.getElementById('refresh-skills-btn');

const artifactsStateEl = document.getElementById('artifacts-state');
const artifactsWorkspace = document.getElementById('artifacts-workspace');
const artifactsListEl = document.getElementById('artifacts-list');
const artifactsPreviewEl = document.getElementById('artifacts-preview');
const refreshArtifactsBtn = document.getElementById('refresh-artifacts-btn');

const routingStatsEl = document.getElementById('routing-stats');
const refreshRoutingBtn = document.getElementById('refresh-routing-btn');

const appToast = document.getElementById('app-toast');

let threadsController = null;
let goalsFeedController = null;
let remindersSearch = null;
let inboxSearch = null;
let skillsSearch = null;

// --- Ember Mascots ---
let headerMascot = null;
let welcomeMascot = null;

function initEmberMascots() {
  if (avatarHeaderSlot) {
    headerMascot = createEmberMascot('idle');
    avatarHeaderSlot.replaceChildren(headerMascot);
  }
  if (welcomeEmberSlot) {
    welcomeMascot = createEmberMascot('idle');
    welcomeEmberSlot.replaceChildren(welcomeMascot);
  }
}

function updateEmberState(pose, { gaze = 0, revertAfterMs = 0 } = {}) {
  if (poseResetTimer) {
    clearTimeout(poseResetTimer);
    poseResetTimer = null;
  }
  setEmberPose(headerMascot, { pose, gaze });
  setEmberPose(welcomeMascot, { pose, gaze });

  const busy = isSending || pose === 'thinking' || pose === 'working';
  if (avatarCaption) {
    avatarCaption.textContent = busy ? 'Thinking' : 'Listening';
  }
  if (threadActivity) {
    threadActivity.hidden = !busy;
    if (busy) threadActivity.textContent = pose === 'working' ? 'Working' : 'Thinking';
  }
  if (revertAfterMs > 0) {
    poseResetTimer = setTimeout(() => {
      updateEmberState(isSending ? 'thinking' : 'idle');
    }, revertAfterMs);
  }
}

// --- Private memory (strictly localStorage, never sent to Sprite) ---
function loadPrivateMemory() {
  try {
    const raw = localStorage.getItem(PRIVATE_MEMORY_KEY);
    return raw ? JSON.parse(raw) : [];
  } catch {
    return [];
  }
}

function savePrivateMemory(notes) {
  privateMemory = notes;
  try {
    localStorage.setItem(PRIVATE_MEMORY_KEY, JSON.stringify(notes));
  } catch {
    // ignore storage quota errors
  }
}

function getAllContextNotes() {
  return [
    ...privateMemory.map((n) => ({ ...n, private: true })),
    ...syncedMemory.map((n) => ({ ...n, private: false })),
  ];
}

// --- Helpers ---
function escapeHtml(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function badgeClassFor(actualSide, badge) {
  if (actualSide === 'offline_fallback' || badge === 'Offline fallback') {
    return 'badge--offline';
  }
  if (actualSide === 'redacted_cloud' || badge === 'Redacted → Cloud') {
    return 'badge--redacted';
  }
  if (actualSide === 'cloud' || badge === 'Cloud') {
    return 'badge--cloud';
  }
  return 'badge--on-device';
}

function formatTodayHeading(date = new Date()) {
  try {
    return new Intl.DateTimeFormat(undefined, {
      weekday: 'long',
      month: 'long',
      day: 'numeric',
    }).format(date);
  } catch {
    return date.toDateString();
  }
}

function formatReminderDueShort(isoString) {
  if (!isoString) return 'Soon';
  const d = new Date(isoString);
  if (Number.isNaN(d.getTime())) return String(isoString).slice(0, 16);
  const now = new Date();
  const sameDay =
    d.getFullYear() === now.getFullYear() &&
    d.getMonth() === now.getMonth() &&
    d.getDate() === now.getDate();
  if (sameDay) {
    return d.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
  }
  return d.toLocaleString([], {
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  });
}

function formatChatTimestamp(date = new Date()) {
  try {
    return date.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
  } catch {
    return '';
  }
}

async function copyTextToClipboard(text) {
  if (navigator.clipboard?.writeText) {
    try {
      await navigator.clipboard.writeText(text);
      return;
    } catch {
      // fall through to textarea fallback
    }
  }
  const ta = document.createElement('textarea');
  ta.value = text;
  ta.setAttribute('readonly', '');
  ta.style.position = 'fixed';
  ta.style.opacity = '0';
  document.body.appendChild(ta);
  ta.select();
  try {
    document.execCommand('copy');
  } finally {
    ta.remove();
  }
}

function getEffectiveRoutingStats(remoteStats = latestRemoteRoutingStats) {
  const stats = remoteStats || {
    total_requests: localStats.total_requests,
    by_actual_side: localStats.by_actual_side,
    tokens_kept_local: localStats.tokens_kept_local,
    tokens_sent_cloud: localStats.tokens_sent_cloud,
    avg_latency_ms:
      localStats.total_requests > 0
        ? Math.round(localStats.total_latency_ms / localStats.total_requests)
        : 0,
  };
  const bySide = stats.by_actual_side || {};
  return {
    total_requests: stats.total_requests ?? 0,
    on_device: bySide.on_device ?? 0,
    cloud: bySide.cloud ?? 0,
    redacted_cloud: bySide.redacted_cloud ?? 0,
    offline_fallback: bySide.offline_fallback ?? 0,
    tokens_kept_local: stats.tokens_kept_local ?? 0,
    avg_latency_ms: Math.round(stats.avg_latency_ms ?? 0),
  };
}

function getOnDeviceDisplay() {
  if (onDeviceState.available) {
    return {
      label: 'Ready on device',
      dotClass: 'home-dot--device',
      statusClass: 'home-status--ready',
    };
  }
  if (onDeviceState.status === 'downloading') {
    return {
      label: 'Downloading…',
      dotClass: 'home-dot--cloud',
      statusClass: '',
    };
  }
  if (onDeviceState.status === 'downloadable') {
    return {
      label: 'Download available',
      dotClass: 'home-dot--redacted',
      statusClass: 'home-status--warn',
    };
  }
  if (onDeviceState.status === 'checking') {
    return {
      label: 'Checking…',
      dotClass: 'home-dot--muted',
      statusClass: 'home-status--muted',
    };
  }
  return {
    label: 'Unavailable',
    dotClass: 'home-dot--redacted',
    statusClass: 'home-status--warn',
  };
}

// --- Home View Rendering ---
function closeAllHomeMenus() {
  if (!homeGrid) return;
  homeGrid.querySelectorAll('.home-card-menu').forEach((m) => m.classList.add('hidden'));
  homeGrid
    .querySelectorAll('.home-more-btn')
    .forEach((b) => b.setAttribute('aria-expanded', 'false'));
}

function createHomeCard({
  id,
  icon,
  title,
  bodyNode,
  primaryFooterLabel,
  onPrimaryClick,
  secondaryFooterLabel,
  onSecondaryClick,
  onRefreshClick,
}) {
  const article = document.createElement('article');
  article.className = 'home-card';
  article.id = id;

  const header = document.createElement('header');
  header.className = 'home-card-header';

  const iconBox = document.createElement('span');
  iconBox.className = 'home-card-icon';
  iconBox.append(createIcon(icon, 19));

  const heading = document.createElement('h2');
  heading.textContent = title;

  const moreWrap = document.createElement('div');
  moreWrap.className = 'home-more-wrap';

  const moreBtn = document.createElement('button');
  moreBtn.type = 'button';
  moreBtn.className = 'home-more-btn';
  moreBtn.setAttribute('aria-label', `${title} options`);
  moreBtn.setAttribute('title', `${title} options`);
  moreBtn.setAttribute('aria-haspopup', 'menu');
  moreBtn.setAttribute('aria-expanded', 'false');
  moreBtn.append(createIcon('more', 18));

  const menu = document.createElement('div');
  menu.className = 'home-card-menu hidden';
  menu.setAttribute('role', 'menu');

  const addMenuItem = (label, fn) => {
    const item = document.createElement('button');
    item.type = 'button';
    item.setAttribute('role', 'menuitem');
    item.textContent = label;
    item.addEventListener('click', (e) => {
      e.stopPropagation();
      closeAllHomeMenus();
      fn();
    });
    menu.append(item);
  };

  addMenuItem(primaryFooterLabel, onPrimaryClick);
  addMenuItem(secondaryFooterLabel, onSecondaryClick);
  if (onRefreshClick) {
    addMenuItem('Refresh', onRefreshClick);
  }

  moreBtn.addEventListener('click', (e) => {
    e.stopPropagation();
    const isHidden = menu.classList.contains('hidden');
    closeAllHomeMenus();
    if (isHidden) {
      menu.classList.remove('hidden');
      moreBtn.setAttribute('aria-expanded', 'true');
    }
  });

  moreWrap.append(moreBtn, menu);
  header.append(iconBox, heading, moreWrap);

  const body = document.createElement('div');
  body.className = 'home-card-body';
  body.append(bodyNode);

  const footer = document.createElement('footer');
  footer.className = 'home-footer';

  const linksRow = document.createElement('div');
  linksRow.className = 'home-card-links';

  const primaryBtn = document.createElement('button');
  primaryBtn.type = 'button';
  primaryBtn.className = 'home-link';
  primaryBtn.textContent = primaryFooterLabel;
  primaryBtn.addEventListener('click', onPrimaryClick);

  const secondaryBtn = document.createElement('button');
  secondaryBtn.type = 'button';
  secondaryBtn.className = 'home-link';
  secondaryBtn.innerHTML = `${iconMarkup('message', 14)}<span>${escapeHtml(secondaryFooterLabel)}</span>`;
  secondaryBtn.addEventListener('click', onSecondaryClick);

  linksRow.append(primaryBtn, secondaryBtn);
  footer.append(linksRow);

  article.append(header, body, footer);
  return article;
}

// --- Floating Toast (Artifact save + Undo) ---
function hideToast() {
  if (toastDismissTimer) {
    clearTimeout(toastDismissTimer);
    toastDismissTimer = null;
  }
  if (appToast) {
    appToast.classList.add('hidden');
    appToast.replaceChildren();
  }
}

function showToast({ message, checkpointId = null, onUndone = null, durationMs = 7000 }) {
  if (!appToast) return;
  if (toastDismissTimer) {
    clearTimeout(toastDismissTimer);
    toastDismissTimer = null;
  }

  appToast.replaceChildren();
  const label = document.createElement('span');
  label.className = 'app-toast__message';
  label.textContent = message;
  appToast.append(label);

  const actionsWrap = document.createElement('div');
  actionsWrap.className = 'app-toast__actions';

  if (checkpointId) {
    const undoBtn = document.createElement('button');
    undoBtn.type = 'button';
    undoBtn.className = 'btn-secondary btn-sm app-toast__undo';
    undoBtn.textContent = 'Undo';
    undoBtn.addEventListener('click', async () => {
      undoBtn.disabled = true;
      undoBtn.textContent = 'Undoing…';
      try {
        await spriteApi.undoCheckpoint(checkpointId);
        if (typeof onUndone === 'function') {
          onUndone();
        }
        await Promise.all([
          refreshArtifacts(),
          refreshMemory(),
          refreshReminders(),
          refreshSkills(),
          refreshTimeline(),
          threadsController?.refreshThreads(),
          goalsFeedController?.refreshGoals(),
        ]);
        showToast({ message: 'Change undone.', durationMs: 3200 });
      } catch (err) {
        showToast({
          message: `Could not undo: ${err?.detail || err?.message || 'error'}`,
          durationMs: 4500,
        });
      }
    });
    actionsWrap.append(undoBtn);
  }

  const closeBtn = document.createElement('button');
  closeBtn.type = 'button';
  closeBtn.className = 'icon-button app-toast__close';
  closeBtn.setAttribute('aria-label', 'Dismiss notification');
  closeBtn.innerHTML = iconMarkup('x', 16);
  closeBtn.addEventListener('click', hideToast);
  actionsWrap.append(closeBtn);

  appToast.append(actionsWrap);
  appToast.classList.remove('hidden');

  if (durationMs > 0) {
    toastDismissTimer = setTimeout(hideToast, durationMs);
  }
}

// --- Weather Geolocation Helper ---
function resolveWeatherLocation({ forceGeo = false } = {}) {
  if (
    appSettings.weatherMode === 'city' &&
    appSettings.lat !== null &&
    appSettings.lon !== null
  ) {
    return Promise.resolve({
      lat: appSettings.lat,
      lon: appSettings.lon,
      label: appSettings.city || 'Saved city',
      isFallback: false,
    });
  }
  if (cachedGeoCoords && !forceGeo) {
    return Promise.resolve(cachedGeoCoords);
  }
  const fallback = {
    lat: DEFAULT_WEATHER_LOCATION.lat,
    lon: DEFAULT_WEATHER_LOCATION.lon,
    label: DEFAULT_WEATHER_LOCATION.label,
    isFallback: true,
  };
  if (typeof navigator === 'undefined' || !navigator.geolocation?.getCurrentPosition) {
    cachedGeoCoords = fallback;
    return Promise.resolve(fallback);
  }
  return new Promise((resolve) => {
    let settled = false;
    const finish = (val) => {
      if (settled) return;
      settled = true;
      cachedGeoCoords = val;
      resolve(val);
    };
    const timer = setTimeout(() => finish(fallback), 3500);
    try {
      navigator.geolocation.getCurrentPosition(
        (pos) => {
          clearTimeout(timer);
          const lat = Number(pos?.coords?.latitude);
          const lon = Number(pos?.coords?.longitude);
          if (Number.isFinite(lat) && Number.isFinite(lon)) {
            finish({
              lat: Number(lat.toFixed(4)),
              lon: Number(lon.toFixed(4)),
              label: 'Local forecast',
              isFallback: false,
            });
          } else {
            finish(fallback);
          }
        },
        () => {
          clearTimeout(timer);
          finish(fallback);
        },
        { enableHighAccuracy: false, timeout: 3200, maximumAge: 600000 }
      );
    } catch {
      clearTimeout(timer);
      finish(fallback);
    }
  });
}

function formatForecastDay(dateStr, index) {
  if (index === 0) return 'Today';
  if (!dateStr) return '';
  const d = new Date(`${dateStr}T12:00:00`);
  if (Number.isNaN(d.getTime())) return String(dateStr);
  try {
    return d.toLocaleDateString([], { weekday: 'short' });
  } catch {
    return String(dateStr);
  }
}

async function refreshWeather({ forceGeo = false } = {}) {
  if (!spriteOnline) {
    weatherState = {
      ...weatherState,
      loading: false,
    };
    renderHome();
    return;
  }
  weatherState.loading = true;
  weatherState.error = null;
  renderHome();
  try {
    const loc = await resolveWeatherLocation({ forceGeo });
    const data = await spriteApi.getWeather({ lat: loc.lat, lon: loc.lon });
    weatherState = {
      loading: false,
      data,
      locationLabel: loc.label,
      coords: { lat: loc.lat, lon: loc.lon },
      error: null,
    };
  } catch (err) {
    weatherState = {
      ...weatherState,
      loading: false,
      error: err?.detail || err?.message || 'Forecast unavailable.',
    };
  }
  renderHome();
}

function buildHomeWeatherCard() {
  const wData = weatherState.data;
  const current = wData?.current || null;
  const daily = wData?.daily || null;
  const tempUnit = wData?.units?.temperature_2m || '°F';
  const windUnit = wData?.units?.wind_speed_10m || 'mph';
  const cardIcon = current ? wmoCodeToIcon(current.weather_code) : 'sun';

  const body = document.createDocumentFragment();

  if (!spriteOnline && !wData) {
    const p = document.createElement('p');
    p.className = 'home-meta';
    p.textContent = 'Connect Sprite backend to load local weather.';
    body.append(p);
  } else if (weatherState.loading && !wData) {
    const p = document.createElement('p');
    p.className = 'home-meta';
    p.textContent = 'Checking local forecast…';
    body.append(p);
  } else if (weatherState.error && !wData) {
    const p = document.createElement('p');
    p.className = 'home-meta';
    p.textContent = weatherState.error;
    body.append(p);
  } else if (current) {
    const locRow = document.createElement('p');
    locRow.className = 'home-location';
    locRow.textContent = weatherState.locationLabel || DEFAULT_WEATHER_LOCATION.label;
    body.append(locRow);

    const grid = document.createElement('div');
    grid.className = 'home-weather';
    const tempText =
      current.temperature_2m !== undefined && current.temperature_2m !== null
        ? `${Math.round(Number(current.temperature_2m))}${tempUnit}`
        : '—';
    const condText = wmoCodeToText(current.weather_code);
    const windText =
      current.wind_speed_10m !== undefined && current.wind_speed_10m !== null
        ? `Wind ${Math.round(Number(current.wind_speed_10m))} ${windUnit}`
        : '';

    grid.innerHTML = `
      <div>
        <span class="home-weather-value">${escapeHtml(tempText)}</span>
        <span class="home-meta">${escapeHtml(condText)}</span>
      </div>
      <div>
        <span class="home-status">${iconMarkup(cardIcon, 16)}<span>${escapeHtml(condText)}</span></span>
        ${windText ? `<p class="home-meta">${escapeHtml(windText)}</p>` : ''}
      </div>
    `;
    body.append(grid);

    const days = Array.isArray(daily?.time) ? daily.time.slice(0, 3) : [];
    if (days.length > 0) {
      const ul = document.createElement('ul');
      ul.className = 'home-rows';
      days.forEach((dayStr, idx) => {
        const hi = daily?.temperature_2m_max?.[idx];
        const lo = daily?.temperature_2m_min?.[idx];
        const code = daily?.weather_code?.[idx];
        const hiLo =
          hi !== undefined && lo !== undefined
            ? `${Math.round(Number(hi))}° / ${Math.round(Number(lo))}°`
            : '';
        const li = document.createElement('li');
        li.innerHTML = `
          <time datetime="${escapeHtml(dayStr)}">${escapeHtml(formatForecastDay(dayStr, idx))}</time>
          <span>${escapeHtml(wmoCodeToText(code))}</span>
          <span class="home-status">${escapeHtml(hiLo)}</span>
        `;
        ul.append(li);
      });
      body.append(ul);
    }
  } else {
    const p = document.createElement('p');
    p.className = 'home-meta';
    p.textContent = 'Weather forecast unavailable right now.';
    body.append(p);
  }

  return createHomeCard({
    id: 'home-card-weather',
    icon: cardIcon,
    title: 'Weather',
    bodyNode: body,
    primaryFooterLabel: 'Refresh forecast',
    onPrimaryClick: () => refreshWeather({ forceGeo: false }),
    secondaryFooterLabel: 'Ask about this',
    onSecondaryClick: () =>
      openChatWithPrompt("What should we wear and plan around today's weather?"),
    onRefreshClick: () => refreshWeather({ forceGeo: true }),
  });
}

function buildHomeInboxCard() {
  const body = document.createDocumentFragment();

  if (!spriteOnline && inboxState.messages.length === 0) {
    const p = document.createElement('p');
    p.className = 'home-meta';
    p.textContent = 'Connect Sprite backend to check household mail.';
    body.append(p);
  } else if (inboxState.disabled) {
    const p = document.createElement('p');
    p.className = 'home-meta';
    p.textContent = 'Email is turned off on this server.';
    body.append(p);
  } else if (inboxState.loading && inboxState.messages.length === 0) {
    const p = document.createElement('p');
    p.className = 'home-meta';
    p.textContent = 'Checking household inbox…';
    body.append(p);
  } else if (inboxState.error && inboxState.messages.length === 0) {
    const p = document.createElement('p');
    p.className = 'home-meta';
    p.textContent = inboxState.error;
    body.append(p);
  } else if (inboxState.messages.length === 0) {
    const p = document.createElement('p');
    p.className = 'home-meta';
    p.textContent = 'Inbox is calm — no messages yet.';
    body.append(p);
  } else {
    const metric = document.createElement('div');
    metric.className = 'home-metric';
    metric.innerHTML = `
      <strong>${inboxState.messages.length}</strong>
      <span>${inboxState.messages.length === 1 ? 'message' : 'messages'}</span>
    `;
    body.append(metric);

    const ul = document.createElement('ul');
    ul.className = 'home-rows';
    inboxState.messages.slice(0, 3).forEach((msg) => {
      const li = document.createElement('li');
      li.className = 'home-row-clickable';
      const rel = formatRelativeTime(msg.timestamp);
      const sender = msg.from ? String(msg.from).split('<')[0].trim() || msg.from : 'Mail';
      const subj = msg.subject || '(No subject)';
      li.innerHTML = `
        <time datetime="${escapeHtml(msg.timestamp || '')}">${escapeHtml(rel || 'Mail')}</time>
        <span><strong>${escapeHtml(sender)}:</strong> ${escapeHtml(subj)}</span>
      `;
      li.addEventListener('click', () => {
        selectTab('inbox');
        if (msg.id) {
          selectInboxMessage(msg.id);
        }
      });
      ul.append(li);
    });
    body.append(ul);
  }

  return createHomeCard({
    id: 'home-card-inbox',
    icon: 'inbox',
    title: 'Inbox',
    bodyNode: body,
    primaryFooterLabel: 'Open Inbox',
    onPrimaryClick: () => selectTab('inbox'),
    secondaryFooterLabel: 'Ask about this',
    onSecondaryClick: () => {
      if (inboxState.messages.length > 0) {
        askAboutInboxMessage(inboxState.messages[0]);
      } else {
        selectTab('inbox');
      }
    },
    onRefreshClick: () => refreshInbox(),
  });
}

function renderHome() {
  if (!homeGrid) return;

  const now = new Date();
  if (homeDateFull) {
    homeDateFull.dateTime = now.toISOString().slice(0, 10);
    homeDateFull.textContent = formatTodayHeading(now);
  }

  const hour = now.getHours();
  const isQuietHours = hour >= 22 || hour < 7;
  const upcomingReminders = getUpcomingReminders(remindersData, now);

  // 1. Today card
  const todayBody = document.createDocumentFragment();
  const quietRow = document.createElement('div');
  quietRow.className = 'home-quiet';
  quietRow.innerHTML = `
    ${iconMarkup('moon', 15)}
    <strong>${isQuietHours ? 'Quiet hours active' : 'Quiet hours · All clear'}</strong>
    <span>${isQuietHours ? 'Until 7:00 AM' : '10:00 PM – 7:00 AM'}</span>
  `;
  todayBody.append(quietRow);

  const remHeading = document.createElement('p');
  remHeading.className = 'home-list-heading';
  remHeading.textContent = 'Next reminders';
  todayBody.append(remHeading);

  if (upcomingReminders.length === 0) {
    const emptyRem = document.createElement('p');
    emptyRem.className = 'home-meta';
    emptyRem.textContent = 'No upcoming reminders scheduled.';
    todayBody.append(emptyRem);
  } else {
    const ul = document.createElement('ul');
    ul.className = 'home-rows';
    upcomingReminders.slice(0, 4).forEach((r) => {
      const li = document.createElement('li');
      li.className = 'home-row-clickable';
      const rep = formatRepeatLabel(r.repeat);
      li.innerHTML = `
        <time datetime="${escapeHtml(r.due_at || '')}">${escapeHtml(formatReminderDueShort(r.due_at))}</time>
        <span>${escapeHtml(r.title)}</span>
        ${rep ? `<span class="home-status">${escapeHtml(rep)}</span>` : ''}
      `;
      li.addEventListener('click', () => selectTab('reminders'));
      ul.append(li);
    });
    todayBody.append(ul);
  }

  const todayCard = createHomeCard({
    id: 'home-card-today',
    icon: 'bell',
    title: 'Today',
    bodyNode: todayBody,
    primaryFooterLabel: 'Open Reminders',
    onPrimaryClick: () => selectTab('reminders'),
    secondaryFooterLabel: 'Ask about this',
    onSecondaryClick: () =>
      openChatWithPrompt("Summarize today's reminders and help me plan ahead."),
    onRefreshClick: () => refreshReminders(),
  });

  // 2. Weather card
  const weatherCard = buildHomeWeatherCard();

  // 3. Inbox card (omitted when email UI is hidden in Settings)
  const inboxCard = appSettings.showEmail ? buildHomeInboxCard() : null;

  // 2. Memory card
  const allNotes = getAllContextNotes();
  const memBody = document.createDocumentFragment();
  const memMetric = document.createElement('div');
  memMetric.className = 'home-metric';
  memMetric.innerHTML = `
    <strong>${allNotes.length}</strong>
    <span>${allNotes.length === 1 ? 'saved note' : 'saved notes'}</span>
  `;
  memBody.append(memMetric);

  const memDetailsWrap = document.createElement('div');
  const syncedValue =
    !spriteOnline && syncedMemory.length === 0 ? 'Offline' : String(syncedMemory.length);
  memDetailsWrap.innerHTML = `
    <div class="home-detail">
      <span>Private · On device</span>
      <span class="home-status"><span class="home-dot home-dot--device"></span>${privateMemory.length}</span>
    </div>
    <div class="home-detail">
      <span>Synced household</span>
      <span class="home-status"><span class="home-dot ${spriteOnline ? 'home-dot--accent' : 'home-dot--muted'}"></span>${escapeHtml(syncedValue)}</span>
    </div>
  `;
  memBody.append(memDetailsWrap);

  if (allNotes.length > 0) {
    const notesHeading = document.createElement('p');
    notesHeading.className = 'home-list-heading';
    notesHeading.textContent = 'Latest notes';
    memBody.append(notesHeading);

    const ul = document.createElement('ul');
    ul.className = 'home-rows';
    allNotes.slice(0, 3).forEach((note) => {
      const li = document.createElement('li');
      li.innerHTML = `
        <span class="home-bullet ${note.private ? '' : 'home-bullet--muted'}" aria-hidden="true"></span>
        <span>${escapeHtml(note.key)}: ${escapeHtml(note.value)}</span>
      `;
      ul.append(li);
    });
    memBody.append(ul);
  } else {
    const emptyMem = document.createElement('p');
    emptyMem.className = 'home-meta';
    emptyMem.textContent =
      'No notes saved yet. Store private codes on device or sync shared family notes.';
    memBody.append(emptyMem);
  }

  const memoryCard = createHomeCard({
    id: 'home-card-memory',
    icon: 'book',
    title: 'Memory',
    bodyNode: memBody,
    primaryFooterLabel: 'Open Memory',
    onPrimaryClick: () => selectTab('memory'),
    secondaryFooterLabel: 'Ask about this',
    onSecondaryClick: () =>
      openChatWithPrompt('What household notes do you remember about us?'),
    onRefreshClick: () => refreshMemory(),
  });

  // 3. Routing card
  const rStats = getEffectiveRoutingStats();
  const nanoDisplay = getOnDeviceDisplay();
  const routingBody = document.createDocumentFragment();

  const routeMetric = document.createElement('div');
  routeMetric.className = 'home-metric';
  routeMetric.innerHTML = `
    <strong>${rStats.total_requests}</strong>
    <span>${rStats.total_requests === 1 ? 'routed turn' : 'routed turns'}</span>
  `;
  routingBody.append(routeMetric);

  const routeDetails = document.createElement('div');
  routeDetails.innerHTML = `
    <div class="home-detail">
      <span>On device</span>
      <span class="home-status"><span class="home-dot home-dot--device"></span>${rStats.on_device}</span>
    </div>
    <div class="home-detail">
      <span>Redacted → Cloud</span>
      <span class="home-status"><span class="home-dot home-dot--redacted"></span>${rStats.redacted_cloud}</span>
    </div>
    <div class="home-detail">
      <span>Cloud</span>
      <span class="home-status"><span class="home-dot home-dot--cloud"></span>${rStats.cloud}</span>
    </div>
    <div class="home-detail">
      <span>Offline fallback</span>
      <span class="home-status"><span class="home-dot home-dot--muted"></span>${rStats.offline_fallback}</span>
    </div>
  `;

  const onDeviceRow = document.createElement('div');
  onDeviceRow.className = 'home-detail';
  const onDeviceLabelSpan = document.createElement('span');
  onDeviceLabelSpan.textContent = 'On-device AI';
  const onDeviceStatusBtn = document.createElement('button');
  onDeviceStatusBtn.type = 'button';
  onDeviceStatusBtn.className = `home-status home-status-btn ${nanoDisplay.statusClass}`;
  onDeviceStatusBtn.title = 'Click for Chrome Built-in AI status & setup instructions';
  onDeviceStatusBtn.innerHTML = `
    <span class="home-dot ${nanoDisplay.dotClass}"></span>${escapeHtml(nanoDisplay.label)}
  `;
  onDeviceStatusBtn.addEventListener('click', () => {
    const willShow = onDeviceHint.classList.contains('hidden');
    onDeviceHint.classList.toggle('hidden', !willShow);
    onDeviceChip.setAttribute('aria-expanded', String(willShow));
    refreshOnDeviceChip();
  });

  onDeviceRow.append(onDeviceLabelSpan, onDeviceStatusBtn);
  routeDetails.append(onDeviceRow);
  routingBody.append(routeDetails);

  const routingCard = createHomeCard({
    id: 'home-card-routing',
    icon: 'route',
    title: 'Routing',
    bodyNode: routingBody,
    primaryFooterLabel: 'Open Routing log',
    onPrimaryClick: () => {
      selectTab('settings');
      document.getElementById('settings-routing-log')?.focus();
    },
    secondaryFooterLabel: 'Ask about this',
    onSecondaryClick: () =>
      openChatWithPrompt('Explain how my private notes and complex requests are routed.'),
    onRefreshClick: () => {
      refreshOnDeviceChip();
      refreshRoutingStats();
    },
  });

  // 4. Ask Ember card
  const emberBody = document.createDocumentFragment();
  const lead = document.createElement('div');
  lead.className = 'home-ember-lead';
  lead.append(createEmberMascot('idle'));

  const copy = document.createElement('div');
  copy.className = 'home-ember-copy';
  copy.innerHTML = `
    <h3>Start a conversation in Main</h3>
    <p>Private notes stay on this device; complex private plans are redacted locally before reaching cloud Gemini.</p>
  `;
  lead.append(copy);
  emberBody.append(lead);

  const actions = document.createElement('div');
  actions.className = 'home-ember-actions';

  const openChatActionBtn = document.createElement('button');
  openChatActionBtn.type = 'button';
  openChatActionBtn.className = 'btn-primary btn-sm';
  openChatActionBtn.innerHTML = `${iconMarkup('message', 15)}<span>Open Chat</span>`;
  openChatActionBtn.addEventListener('click', () => openChatWithPrompt(''));

  const privateNoteBtn = document.createElement('button');
  privateNoteBtn.type = 'button';
  privateNoteBtn.className = 'btn-secondary btn-sm';
  privateNoteBtn.innerHTML = `${iconMarkup('shield', 15)}<span>Private note</span>`;
  privateNoteBtn.addEventListener('click', () =>
    openChatWithPrompt("Note our alarm code is 4829 and Mia's pediatrician is Dr. Sarah Lin.")
  );

  actions.append(openChatActionBtn, privateNoteBtn);
  emberBody.append(actions);

  const askEmberCard = createHomeCard({
    id: 'home-card-ember',
    icon: 'sparkle',
    title: 'Ask Ember',
    bodyNode: emberBody,
    primaryFooterLabel: 'Open Chat',
    onPrimaryClick: () => openChatWithPrompt(''),
    secondaryFooterLabel: 'Ask about today',
    onSecondaryClick: () =>
      openChatWithPrompt('Give me a quick morning brief for our household today.'),
  });

  const goalsCard = goalsFeedController?.buildGoalsCard() || null;
  const feedCard = goalsFeedController?.buildFeedCard() || null;

  const homeCards = [
    todayCard,
    weatherCard,
    ...(goalsCard ? [goalsCard] : []),
    ...(feedCard ? [feedCard] : []),
    ...(inboxCard ? [inboxCard] : []),
    memoryCard,
    routingCard,
    askEmberCard,
  ];
  homeGrid.replaceChildren(...homeCards);
}

// --- Chat Helpers & Message Rendering ---
function scrollChatToBottom() {
  if (chatScroll) {
    chatScroll.scrollTop = chatScroll.scrollHeight;
  } else {
    chatMessages.scrollTop = chatMessages.scrollHeight;
  }
}

function resizeChatInput() {
  chatInput.style.height = 'auto';
  chatInput.style.height = `${Math.min(chatInput.scrollHeight, 132)}px`;
}

function markChatActive() {
  if (chatView) chatView.classList.add('is-chatting');
}

function openChatWithPrompt(prefill = '') {
  selectTab('chat');
  if (prefill) {
    chatInput.value = prefill;
    resizeChatInput();
    updateEmberState('listening', { gaze: 0.2, revertAfterMs: 1650 });
  }
  chatInput.focus();
}

function applyChatSearchFilter() {
  const resultsEl = document.getElementById('chat-search-results');
  if (resultsEl && !resultsEl.classList.contains('hidden')) {
    return;
  }
  const query = chatSearchInput ? chatSearchInput.value.trim().toLowerCase() : '';
  const allMsgs = Array.from(chatMessages.querySelectorAll('.msg:not(.msg--thinking)'));
  if (!query || chatFindBar?.classList.contains('hidden')) {
    allMsgs.forEach((el) => el.classList.remove('hidden'));
    return;
  }
  let matches = 0;
  allMsgs.forEach((el) => {
    const bodyText = el.querySelector('.msg__body')?.textContent?.toLowerCase() || '';
    const hit = bodyText.includes(query);
    el.classList.toggle('hidden', !hit);
    if (hit) matches += 1;
  });
  if (chatSearchCount) {
    chatSearchCount.textContent = matches === 1 ? '1 match' : `${matches} matches`;
  }
}

function clearChatTranscript() {
  chatMessages.replaceChildren();
  chatView?.classList.remove('is-chatting');
}

function renderStoredMessages(messages = []) {
  clearChatTranscript();
  if (!Array.isArray(messages) || messages.length === 0) return;
  markChatActive();
  let lastUserPrompt = '';
  messages.forEach((m) => {
    const text = String(m?.content ?? '');
    if (m?.role === 'user') {
      lastUserPrompt = text;
      const article = document.createElement('article');
      article.className = 'msg msg--user';
      article.innerHTML = `<div class="msg__body">${escapeHtml(text)}</div>`;
      chatMessages.appendChild(article);
      return;
    }

    const article = document.createElement('article');
    article.className = 'msg msg--ember';
    const content = document.createElement('div');
    content.className = 'msg__content';

    const card = document.createElement('div');
    card.className = 'msg__card';
    card.innerHTML = `<div class="msg__body">${renderMarkdown(text)}</div>`;
    content.append(card);

    const meta = m?.meta && typeof m.meta === 'object' ? m.meta : {};
    if (meta.badge) {
      const bClass = badgeClassFor(meta.actualSide, meta.badge);
      const routeRow = document.createElement('div');
      routeRow.className = 'msg__route-row';
      routeRow.innerHTML = `<span class="badge badge--compact ${bClass}">${escapeHtml(meta.badge)}</span>`;
      content.append(routeRow);
    }

    const createdDate = m?.created_at ? new Date(m.created_at) : new Date();
    const safeCreated = Number.isNaN(createdDate.getTime()) ? new Date() : createdDate;
    const toolbar = buildMessageToolbar({
      copyText: text,
      retryPrompt: lastUserPrompt,
      createdAt: safeCreated,
      replyResult: meta.route
        ? { text, route: meta.route, actualSide: meta.actualSide }
        : null,
    });
    content.append(toolbar);
    article.append(createEmberMascot('idle'), content);
    chatMessages.appendChild(article);
  });
  scrollChatToBottom();
}

function appendUserMessage(text) {
  markChatActive();
  const article = document.createElement('article');
  article.className = 'msg msg--user';
  article.innerHTML = `<div class="msg__body">${escapeHtml(text)}</div>`;
  chatMessages.appendChild(article);
  applyChatSearchFilter();
  scrollChatToBottom();
}

function appendThinkingMessage() {
  markChatActive();
  const article = document.createElement('article');
  article.className = 'msg msg--thinking';
  const content = document.createElement('div');
  content.className = 'msg__content';
  content.innerHTML = `
    <div class="msg__card" role="status">
      <span>Thinking</span>
      <span class="typing-dots" aria-hidden="true"><i></i><i></i><i></i></span>
    </div>
  `;
  article.append(createEmberMascot('thinking'), content);
  chatMessages.appendChild(article);
  scrollChatToBottom();
  return article;
}

function buildWebSearchBlock(webSearches = []) {
  if (!Array.isArray(webSearches) || webSearches.length === 0) return null;
  const wrap = document.createElement('div');
  wrap.className = 'tool-searches';

  webSearches.forEach((search) => {
    const group = document.createElement('div');
    group.className = 'tool-search-group';

    const chip = document.createElement('div');
    chip.className = 'tool-chip';
    const rawProvider = search?.provider || toolsStatus?.web_search?.provider || '';
    const provider = String(rawProvider).trim();
    const chipLabel = provider ? `Searched the web · ${provider}` : 'Searched the web';
    chip.innerHTML = iconMarkup('globe', 14);
    const chipSpan = document.createElement('span');
    chipSpan.textContent = chipLabel;
    chip.append(chipSpan);
    group.append(chip);

    const safeLinks = (Array.isArray(search?.results) ? search.results : [])
      .filter((item) => item && isSafeHttpUrl(item.url))
      .slice(0, 5);

    if (safeLinks.length > 0) {
      const list = document.createElement('div');
      list.className = 'tool-search-links';
      safeLinks.forEach((item) => {
        const a = document.createElement('a');
        a.className = 'tool-search-link';
        a.href = item.url;
        a.target = '_blank';
        a.rel = 'noopener noreferrer';

        let host = '';
        try {
          host = new URL(item.url).hostname.replace(/^www\./, '');
        } catch {
          host = '';
        }

        const titleSpan = document.createElement('span');
        titleSpan.className = 'tool-search-link__title';
        titleSpan.textContent = item.title || host || item.url;
        a.append(titleSpan);

        if (host) {
          const hostSpan = document.createElement('span');
          hostSpan.className = 'tool-search-link__host';
          hostSpan.textContent = host;
          a.append(hostSpan);
        }

        a.insertAdjacentHTML('beforeend', iconMarkup('external', 12));
        list.append(a);
      });
      group.append(list);
    }

    wrap.append(group);
  });

  return wrap;
}

function buildEmailDraftCard(draft = {}) {
  const card = document.createElement('div');
  card.className = 'tool-draft-card card';

  const header = document.createElement('div');
  header.className = 'tool-draft-card__header';

  const titleWrap = document.createElement('div');
  titleWrap.className = 'tool-draft-card__title';
  titleWrap.innerHTML = `${iconMarkup('mail', 16)}<span>Email draft</span>`;

  const statusBadge = document.createElement('span');
  statusBadge.className = 'badge badge--redacted';
  statusBadge.textContent = 'Confirm to send';

  header.append(titleWrap, statusBadge);

  const fields = document.createElement('div');
  fields.className = 'tool-draft-card__fields';

  const toLabel = document.createElement('label');
  toLabel.className = 'field-group';
  const toTitle = document.createElement('span');
  toTitle.textContent = 'To';
  const toInput = document.createElement('input');
  toInput.type = 'email';
  toInput.name = 'to';
  toInput.placeholder = 'recipient@example.com';
  toInput.value = String(draft.to ?? '');
  toLabel.append(toTitle, toInput);

  const subjLabel = document.createElement('label');
  subjLabel.className = 'field-group';
  const subjTitle = document.createElement('span');
  subjTitle.textContent = 'Subject';
  const subjInput = document.createElement('input');
  subjInput.type = 'text';
  subjInput.name = 'subject';
  subjInput.placeholder = 'Subject';
  subjInput.value = String(draft.subject ?? '');
  subjLabel.append(subjTitle, subjInput);

  const bodyLabel = document.createElement('label');
  bodyLabel.className = 'field-group';
  const bodyTitle = document.createElement('span');
  bodyTitle.textContent = 'Message';
  const bodyInput = document.createElement('textarea');
  bodyInput.name = 'body';
  bodyInput.rows = 4;
  bodyInput.placeholder = 'Write your message…';
  bodyInput.value = String(draft.text ?? '');
  bodyLabel.append(bodyTitle, bodyInput);

  fields.append(toLabel, subjLabel, bodyLabel);

  const feedback = document.createElement('p');
  feedback.className = 'tool-draft-card__status hidden';
  feedback.setAttribute('role', 'status');

  const footer = document.createElement('div');
  footer.className = 'tool-draft-card__actions';

  const cancelBtn = document.createElement('button');
  cancelBtn.type = 'button';
  cancelBtn.className = 'btn-ghost btn-sm';
  cancelBtn.dataset.action = 'cancel';
  cancelBtn.textContent = 'Cancel';

  const sendEmailBtn = document.createElement('button');
  sendEmailBtn.type = 'button';
  sendEmailBtn.className = 'btn-primary btn-sm';
  sendEmailBtn.dataset.action = 'send';
  sendEmailBtn.innerHTML = `${iconMarkup('send', 14)}<span>Send</span>`;

  const setControlsDisabled = (disabled) => {
    toInput.disabled = disabled;
    subjInput.disabled = disabled;
    bodyInput.disabled = disabled;
    cancelBtn.disabled = disabled;
    sendEmailBtn.disabled = disabled;
  };

  cancelBtn.addEventListener('click', () => {
    setControlsDisabled(true);
    statusBadge.className = 'badge badge--offline';
    statusBadge.textContent = 'Cancelled';
    feedback.textContent = 'Draft cancelled — nothing was sent.';
    feedback.classList.remove('hidden', 'tool-draft-card__status--error');
    footer.classList.add('hidden');
  });

  sendEmailBtn.addEventListener('click', async () => {
    const to = toInput.value.trim();
    const subject = subjInput.value.trim();
    const text = bodyInput.value.trim();

    if (!to || !subject || !text) {
      feedback.textContent = 'Recipient, subject, and message body are required.';
      feedback.classList.remove('hidden');
      feedback.classList.add('tool-draft-card__status--error');
      return;
    }

    setControlsDisabled(true);
    feedback.textContent = 'Sending email…';
    feedback.classList.remove('hidden', 'tool-draft-card__status--error');

    try {
      const result = await spriteApi.sendEmail({
        to,
        subject,
        text,
        confirmed: true,
      });
      statusBadge.className = 'badge badge--on-device';
      statusBadge.textContent = 'Sent';
      feedback.textContent = `Sent to ${result?.to || to}.`;
      footer.classList.add('hidden');
    } catch (err) {
      setControlsDisabled(false);
      statusBadge.className = 'badge badge--redacted';
      statusBadge.textContent = 'Not sent';
      const msg =
        err?.status === 403
          ? 'Email is turned off on this server'
          : err?.detail || err?.message || 'Could not send email.';
      feedback.textContent = msg;
      feedback.classList.remove('hidden');
      feedback.classList.add('tool-draft-card__status--error');
    }
  });

  footer.append(cancelBtn, sendEmailBtn);
  card.append(header, fields, feedback, footer);
  return card;
}

function buildMessageToolbar({ copyText, retryPrompt, createdAt, replyResult = null }) {
  const toolbar = document.createElement('div');
  toolbar.className = 'message-toolbar';

  const actions = document.createElement('div');
  actions.className = 'message-inline-actions';

  // Copy button
  const copyBtn = document.createElement('button');
  copyBtn.type = 'button';
  copyBtn.className = 'icon-button copy-btn';
  copyBtn.setAttribute('aria-label', 'Copy reply');
  copyBtn.title = 'Copy reply';
  copyBtn.innerHTML = iconMarkup('copy', 18);
  let copyTimer = null;
  copyBtn.addEventListener('click', async () => {
    copyBtn.dataset.copied = 'true';
    copyBtn.innerHTML = iconMarkup('check', 18);
    if (copyTimer) clearTimeout(copyTimer);
    copyTimer = setTimeout(() => {
      delete copyBtn.dataset.copied;
      copyBtn.innerHTML = iconMarkup('copy', 18);
    }, 1600);
    await copyTextToClipboard(copyText);
  });

  // Retry button (resends preceding user prompt)
  const retryBtn = document.createElement('button');
  retryBtn.type = 'button';
  retryBtn.className = 'icon-button retry-btn';
  retryBtn.setAttribute('aria-label', 'Retry');
  retryBtn.title = 'Retry prompt';
  retryBtn.disabled = !retryPrompt || isSending;
  retryBtn.innerHTML = iconMarkup('retry', 18);
  if (retryPrompt) {
    retryBtn.addEventListener('click', () => {
      submitChatPrompt(retryPrompt);
    });
  }

  // Thumbs up / Thumbs down toggle buttons
  let currentVote = null;
  const upBtn = document.createElement('button');
  upBtn.type = 'button';
  upBtn.className = 'icon-button vote-btn';
  upBtn.dataset.vote = 'up';
  upBtn.setAttribute('aria-label', 'Helpful');
  upBtn.title = 'Helpful';
  upBtn.setAttribute('aria-pressed', 'false');
  upBtn.innerHTML = iconMarkup('thumbs-up', 18);

  const downBtn = document.createElement('button');
  downBtn.type = 'button';
  downBtn.className = 'icon-button vote-btn';
  downBtn.dataset.vote = 'down';
  downBtn.setAttribute('aria-label', 'Unhelpful');
  downBtn.title = 'Unhelpful';
  downBtn.setAttribute('aria-pressed', 'false');
  downBtn.innerHTML = iconMarkup('thumbs-down', 18);

  const syncVotes = (next) => {
    currentVote = currentVote === next ? null : next;
    upBtn.setAttribute('aria-pressed', String(currentVote === 'up'));
    downBtn.setAttribute('aria-pressed', String(currentVote === 'down'));
  };
  upBtn.addEventListener('click', () => syncVotes('up'));
  downBtn.addEventListener('click', () => syncVotes('down'));

  actions.append(copyBtn, retryBtn, upBtn, downBtn);

  // Save to Artifacts button — strictly gated by never-save-private rule
  if (replyResult && canSaveReplyAsArtifact(replyResult)) {
    const saveBtn = document.createElement('button');
    saveBtn.type = 'button';
    saveBtn.className = 'save-artifact-btn';
    saveBtn.title = 'Save reply to Artifacts';
    saveBtn.setAttribute('aria-label', 'Save reply to Artifacts');

    const renderUnsaved = () => {
      saveBtn.disabled = false;
      delete saveBtn.dataset.saved;
      saveBtn.innerHTML = `${iconMarkup('bookmark', 15)}<span>Save</span>`;
    };
    renderUnsaved();

    saveBtn.addEventListener('click', async () => {
      if (saveBtn.dataset.saved === 'true') {
        selectTab('artifacts');
        return;
      }
      saveBtn.disabled = true;
      try {
        const title = inferArtifactTitle(replyResult.text);
        const kind = inferArtifactKind(replyResult.text);
        const created = await spriteApi.createArtifact({
          title,
          kind,
          content: replyResult.text,
        });
        saveBtn.dataset.saved = 'true';
        saveBtn.disabled = false;
        saveBtn.innerHTML = `${iconMarkup('check', 15)}<span>Saved</span>`;
        if (created?.artifact?.id) {
          selectedArtifactId = created.artifact.id;
        }
        await Promise.all([refreshArtifacts(), refreshTimeline()]);
        showToast({
          message: `Saved "${title.slice(0, 42)}${title.length > 42 ? '…' : ''}" to Artifacts`,
          checkpointId: created?.checkpoint_id || null,
          onUndone: renderUnsaved,
        });
      } catch (err) {
        renderUnsaved();
        showToast({
          message: `Could not save artifact: ${err?.detail || err?.message || 'Sprite offline'}`,
          durationMs: 4500,
        });
      }
    });

    actions.append(saveBtn);
  }

  const timeWrap = document.createElement('div');
  timeWrap.className = 'message-route';
  const timeEl = document.createElement('time');
  timeEl.dateTime = createdAt.toISOString();
  timeEl.title = createdAt.toLocaleString();
  timeEl.textContent = formatChatTimestamp(createdAt);
  timeWrap.append(timeEl);

  toolbar.append(actions, timeWrap);
  return toolbar;
}

function appendEmberMessage(res, retryPrompt = '') {
  markChatActive();
  const article = document.createElement('article');
  article.className = 'msg msg--ember';

  const bClass = badgeClassFor(res.actualSide, res.badge);
  const redactedCount = res.redactionMapping
    ? Object.keys(res.redactionMapping).length
    : 0;

  const redactedBlock = res.redactedPrompt
    ? `<p><strong>Redacted prompt sent to cloud:</strong> <code>${escapeHtml(res.redactedPrompt)}</code> (${redactedCount} placeholder${redactedCount === 1 ? '' : 's'} restored locally)</p>`
    : '';

  const content = document.createElement('div');
  content.className = 'msg__content';

  const searchBlock = buildWebSearchBlock(res.webSearches);
  if (searchBlock) {
    content.append(searchBlock);
  }

  const card = document.createElement('div');
  card.className = 'msg__card';
  card.innerHTML = `<div class="msg__body">${renderMarkdown(res.text)}</div>`;
  content.append(card);

  if (Array.isArray(res.emailDrafts) && res.emailDrafts.length > 0) {
    res.emailDrafts.forEach((draft) => {
      content.append(buildEmailDraftCard(draft));
    });
  }

  if (Array.isArray(res.approvals) && res.approvals.length > 0) {
    res.approvals.forEach((proposal) => {
      content.append(
        buildApprovalCard(proposal, {
          spriteApi: spriteOnline ? spriteApi : null,
          showToast,
          onApproved: async (toolName) => {
            if (toolName === 'create_reminder') {
              await Promise.all([refreshReminders(), refreshTimeline()]);
            } else if (toolName === 'save_memory') {
              await Promise.all([refreshMemory(), refreshTimeline()]);
            }
          },
        })
      );
    });
  }

  const routeRow = document.createElement('div');
  routeRow.className = 'msg__route-row';
  routeRow.innerHTML = `
    <span class="badge badge--compact ${bClass}">${escapeHtml(res.badge)}</span>
    <button type="button" class="why-btn" aria-expanded="false">Why?</button>
    <span class="msg__latency">· ${res.latencyMs}ms</span>
  `;

  const whyDetails = document.createElement('div');
  whyDetails.className = 'why-details hidden';
  whyDetails.innerHTML = `
    <p><strong>Rule:</strong> <code>${escapeHtml(res.routeDecision.rule_id)}</code> — ${escapeHtml(res.routeDecision.reason)}</p>
    <p><strong>Ran on:</strong> ${escapeHtml(res.ranOn)} · <strong>Latency:</strong> ${res.latencyMs} ms · <strong>Classifier:</strong> ${res.usedFallbackClassifier ? 'local regex fallback' : 'on-device AI'}</p>
    <p><strong>Signals:</strong> sensitive=${res.classifier.sensitive}, complexity=${res.classifier.complexity}, world_knowledge=${res.classifier.needs_world_knowledge}</p>
    ${redactedBlock}
  `;

  const whyBtn = routeRow.querySelector('.why-btn');
  const routeBadge = routeRow.querySelector('.badge');
  const toggleWhy = () => {
    const open = whyDetails.classList.toggle('hidden') === false;
    whyBtn.setAttribute('aria-expanded', String(open));
  };
  whyBtn.addEventListener('click', toggleWhy);
  routeBadge.addEventListener('click', toggleWhy);

  const toolbar = buildMessageToolbar({
    copyText: res.text,
    retryPrompt,
    createdAt: new Date(),
    replyResult: res,
  });

  content.append(routeRow, whyDetails, toolbar);
  article.append(createEmberMascot('idle'), content);
  chatMessages.appendChild(article);
  applyChatSearchFilter();
  scrollChatToBottom();
}

function appendErrorMessage(message, retryPrompt = '') {
  markChatActive();
  const article = document.createElement('article');
  article.className = 'msg msg--error';

  const content = document.createElement('div');
  content.className = 'msg__content';

  const card = document.createElement('div');
  card.className = 'msg__card';
  card.innerHTML = `<div class="msg__body">${escapeHtml(message)}</div>`;

  const toolbar = buildMessageToolbar({
    copyText: message,
    retryPrompt,
    createdAt: new Date(),
  });

  content.append(card, toolbar);
  article.append(createEmberMascot('concerned'), content);
  chatMessages.appendChild(article);
  applyChatSearchFilter();
  scrollChatToBottom();
}

function syncRetryButtonsDisabled() {
  chatMessages.querySelectorAll('.retry-btn').forEach((btn) => {
    btn.disabled = isSending;
  });
}

async function submitChatPrompt(rawPrompt, { initialRedactionMapping = null } = {}) {
  const prompt = String(rawPrompt ?? '').trim();
  if (!prompt || isSending) return;

  isSending = true;
  sendBtn.disabled = true;
  syncRetryButtonsDisabled();

  appendUserMessage(prompt);
  updateEmberState('thinking');
  const thinkingEl = appendThinkingMessage();

  try {
    const keepLocal = Boolean(
      keepOnDeviceToggle ? keepOnDeviceToggle.checked : appSettings.keepOnDevice
    );
    const res = await runAssistant(prompt, {
      keepOnDevice: keepLocal,
      online: navigator.onLine,
      // No on-device model (probe finished and said unavailable) -> cloud by default.
      onDeviceAvailable: onDeviceState.status === 'checking' ? true : Boolean(onDeviceState.available),
      contextNotes: getAllContextNotes(),
      apiClient: spriteOnline ? spriteApi : null,
      toolsStatus: spriteOnline ? filterToolsStatus(toolsStatus, appSettings) : null,
      initialRedactionMapping: initialRedactionMapping || undefined,
    });

    thinkingEl.remove();

    localStats.total_requests += 1;
    localStats.by_actual_side[res.actualSide] =
      (localStats.by_actual_side[res.actualSide] || 0) + 1;
    localStats.tokens_kept_local += res.tokensLocal;
    localStats.tokens_sent_cloud += res.tokensCloud;
    localStats.total_latency_ms += res.latencyMs;

    appendEmberMessage(res, prompt);
    isSending = false;
    updateEmberState('happy', { revertAfterMs: 1400 });
    void threadsController?.recordTurn({ userText: prompt, assistantRes: res });
    refreshRoutingStats();
  } catch (err) {
    thinkingEl.remove();
    isSending = false;
    appendErrorMessage(err?.message || 'Unable to complete request.', prompt);
    updateEmberState('concerned', { revertAfterMs: 1600 });
  } finally {
    isSending = false;
    sendBtn.disabled = false;
    syncRetryButtonsDisabled();
    chatInput.focus();
  }
}

// --- Status indicators & Settings sync ---
function isKeepOnDeviceActive() {
  return Boolean(keepOnDeviceToggle ? keepOnDeviceToggle.checked : appSettings.keepOnDevice);
}

function getRoutingExplanation(keepOnDevice) {
  return keepOnDevice
    ? 'Runs every prompt strictly on this device and disables cloud tools.'
    : 'Private low-complexity notes stay on device; complex private prompts are redacted locally before cloud inference.';
}

function updateSidebarMode() {
  const keepLocal = isKeepOnDeviceActive();
  const modeText = !navigator.onLine
    ? 'Offline mode'
    : keepLocal
      ? 'On-device only'
      : 'Hybrid mode';
  if (sidebarModeLabel) sidebarModeLabel.textContent = modeText;
  if (drawerModeLabel) drawerModeLabel.textContent = modeText;
  if (moreModeLabel) moreModeLabel.textContent = modeText;
  if (settingsRoutingSelect) {
    settingsRoutingSelect.value = keepLocal ? 'keep_on_device' : 'smart_hybrid';
  }
  if (settingsRoutingExplanation) {
    settingsRoutingExplanation.textContent = getRoutingExplanation(keepLocal);
  }
}

function syncToolsGating() {
  if (isFirebaseConfigured()) {
    syncCloudModelTools(filterToolsStatus(toolsStatus, appSettings), {
      online: navigator.onLine && spriteOnline,
      keepOnDevice: isKeepOnDeviceActive(),
    });
  }
}

function applyKeepOnDeviceSetting(enabled, { persist = false } = {}) {
  const keepLocal = Boolean(enabled);
  if (persist) {
    appSettings = saveSettings({
      keepOnDevice: keepLocal,
      routingMode: keepLocal ? 'keep_on_device' : 'smart_hybrid',
    });
  }
  if (keepOnDeviceToggle) {
    keepOnDeviceToggle.checked = keepLocal;
  }
  if (settingsRoutingSelect) {
    settingsRoutingSelect.value = keepLocal ? 'keep_on_device' : 'smart_hybrid';
  }
  if (settingsRoutingExplanation) {
    settingsRoutingExplanation.textContent = getRoutingExplanation(keepLocal);
  }
  updateRoutePreview();
}

function applyEmailVisibility() {
  const showEmail = appSettings.showEmail !== false;
  document.querySelectorAll('[data-view="inbox"], [data-tab="inbox"]').forEach((el) => {
    el.classList.toggle('hidden', !showEmail);
    el.hidden = !showEmail;
  });
  if (settingsShowEmailCheckbox) {
    settingsShowEmailCheckbox.checked = showEmail;
  }
  if (!showEmail) {
    openInboxReplyId = null;
    if (currentView === 'inbox') {
      selectTab('home');
    }
  }
  renderInboxReader();
  syncToolsGating();
  renderHome();
}

function updateOnlineStatus() {
  const online = navigator.onLine;
  if (offlinePill) {
    offlinePill.classList.toggle('status-pill--online', online);
    offlinePill.classList.toggle('status-pill--offline', !online);
  }
  if (offlineLabel) {
    offlineLabel.textContent = online ? 'Online' : 'Offline — local only';
  }
  updateRoutePreview();
  updateSidebarMode();
  syncToolsGating();
}

function updateRoutePreview() {
  if (isKeepOnDeviceActive()) {
    if (routePreview) routePreview.textContent = 'Forcing on-device (ONLY_ON_DEVICE)';
    if (chatInput) chatInput.placeholder = 'Message Hearth (on device)…';
  } else if (!navigator.onLine) {
    if (routePreview) routePreview.textContent = 'Offline — will use on-device fallback';
    if (chatInput) chatInput.placeholder = 'Message Hearth…';
  } else {
    if (routePreview) routePreview.textContent = 'Smart routing active';
    if (chatInput) chatInput.placeholder = 'Message Hearth…';
  }
  updateSidebarMode();
  syncToolsGating();
}

function syncSettingsView() {
  const nanoDisplay = getOnDeviceDisplay();
  if (settingsNanoStatus) {
    settingsNanoStatus.className = `home-status ${nanoDisplay.statusClass}`.trim();
    settingsNanoStatus.innerHTML = `<span class="home-dot ${nanoDisplay.dotClass}"></span>${escapeHtml(nanoDisplay.label)}`;
  }
  if (settingsSpriteStatus) {
    const dotClass = spriteOnline ? 'home-dot--device' : 'home-dot--muted';
    const label = spriteOnline ? 'Connected' : 'Offline / Local';
    settingsSpriteStatus.innerHTML = `<span class="home-dot ${dotClass}"></span>${escapeHtml(label)}`;
  }
  const deviceLabel = getRegisteredDeviceLabel();
  if (settingsSpriteDeviceRow && settingsSpriteDevice) {
    if (deviceLabel) {
      settingsSpriteDevice.textContent = deviceLabel;
      settingsSpriteDeviceRow.classList.remove('hidden');
    } else {
      settingsSpriteDevice.textContent = '';
      settingsSpriteDeviceRow.classList.add('hidden');
    }
  }
  if (settingsNanoHint) {
    settingsNanoHint.textContent = onDeviceState.hint || '';
  }
  if (weatherModeLocationRadio) {
    weatherModeLocationRadio.checked = appSettings.weatherMode !== 'city';
  }
  if (weatherModeCityRadio) {
    weatherModeCityRadio.checked = appSettings.weatherMode === 'city';
  }
  if (
    settingsWeatherCityInput &&
    document.activeElement !== settingsWeatherCityInput &&
    !settingsWeatherCityInput.value &&
    appSettings.city
  ) {
    settingsWeatherCityInput.value = appSettings.city;
  }
  if (settingsWeatherResolved) {
    if (appSettings.weatherMode === 'city' && appSettings.city) {
      settingsWeatherResolved.textContent = appSettings.city;
      settingsWeatherResolved.classList.remove('hidden');
    } else {
      settingsWeatherResolved.classList.add('hidden');
    }
  }
  if (settingsShowEmailCheckbox) {
    settingsShowEmailCheckbox.checked = appSettings.showEmail !== false;
  }
  if (settingsFeedTopicsInput && document.activeElement !== settingsFeedTopicsInput) {
    settingsFeedTopicsInput.value = (appSettings.feedTopics || []).join(', ');
  }
  updateSidebarMode();
}

async function refreshOnDeviceChip() {
  const probe = await checkOnDeviceAvailability();
  onDeviceState = probe;
  onDeviceChip.classList.remove(
    'status-chip--checking',
    'status-chip--ready',
    'status-chip--unavailable'
  );
  if (probe.available) {
    onDeviceChip.classList.add('status-chip--ready');
    onDeviceLabel.textContent = 'On-device AI ready';
  } else {
    onDeviceChip.classList.add('status-chip--unavailable');
    onDeviceLabel.textContent =
      probe.status === 'downloadable' || probe.status === 'downloading'
        ? `On-device AI: ${probe.status}`
        : 'On-device AI unavailable';
    onDeviceHint.classList.remove('hidden');
  }
  onDeviceHintText.textContent = probe.hint;
  syncSettingsView();
  renderHome();
}

async function refreshToolsStatus({ refresh = false } = {}) {
  if (!spriteOnline) return;
  try {
    toolsStatus = await spriteApi.getToolsStatus({ refresh: refresh || hasLoadedToolsOnce });
    hasLoadedToolsOnce = true;
    syncToolsGating();
  } catch {
    toolsStatus = null;
  }
}

async function checkSpriteHealth() {
  if (!navigator.onLine) {
    spriteOnline = false;
    spriteLabel.textContent = 'Sprite offline';
    syncSettingsView();
    syncToolsGating();
    threadsController?.refreshThreads();
    goalsFeedController?.refreshGoals();
    goalsFeedController?.refreshFeed();
    renderAllEmptyFallbacks();
    renderHome();
    return;
  }
  try {
    await spriteApi.healthz();
    spriteOnline = true;
    spritePill.classList.remove('status-pill--muted');
    spritePill.classList.add('status-pill--online');
    spriteLabel.textContent = 'Sprite connected';
    syncSettingsView();
    await Promise.all([
      refreshToolsStatus({ refresh: hasLoadedToolsOnce }),
      threadsController?.refreshThreads(),
      goalsFeedController?.refreshGoals(),
      goalsFeedController?.refreshFeed(),
      refreshMemory(),
      refreshReminders(),
      refreshTimeline(),
      refreshRoutingStats(),
      refreshWeather(),
      ...(appSettings.showEmail ? [refreshInbox()] : []),
      refreshSkills(),
      refreshArtifacts(),
    ]);
    syncSettingsView();
  } catch {
    spriteOnline = false;
    spritePill.classList.remove('status-pill--online');
    spritePill.classList.add('status-pill--muted');
    spriteLabel.textContent = 'Sprite unreachable';
    syncSettingsView();
    syncToolsGating();
    threadsController?.refreshThreads();
    goalsFeedController?.refreshGoals();
    goalsFeedController?.refreshFeed();
    renderAllEmptyFallbacks();
    renderRoutingStats(null);
  }
}

// --- Side Panel / Workspace View Renderers ---
function renderEmptyState(container, message, withMascot = false) {
  if (!container) return;
  const box = document.createElement('div');
  box.className = 'empty-state';
  if (withMascot) {
    box.append(createEmberMascot('sleeping'));
  }
  const text = document.createElement('p');
  text.style.margin = '0';
  text.textContent = message;
  box.append(text);
  container.replaceChildren(box);
}

function renderAllEmptyFallbacks() {
  renderMemoryList();
  renderInboxView();
  renderSkillsGrid();
  renderArtifactsView();
  if (!spriteOnline) {
    if (remindersData.length === 0) {
      renderEmptyState(remindersList, 'Connect Sprite backend to view & schedule reminders.');
    }
    renderEmptyState(
      timelineList,
      'Connect Sprite backend to view timeline checkpoints.',
      true
    );
  }
}

function renderMemoryList() {
  if (!memoryList) return;
  const combined = getAllContextNotes();
  if (combined.length === 0) {
    renderEmptyState(memoryList, 'No household notes yet. Add a synced or private note above.');
  } else {
    const sections = groupMemoryByKind(combined).filter((sec) => sec.notes.length > 0);
    const groupsWrap = document.createElement('div');
    groupsWrap.className = 'memory-groups';

    for (const sec of sections) {
      const secEl = document.createElement('section');
      secEl.className = 'memory-kind-section';
      secEl.dataset.kind = sec.kind;

      const header = document.createElement('div');
      header.className = 'memory-kind-header';
      header.innerHTML = `${iconMarkup(sec.icon, 15)}<span>${escapeHtml(sec.label)}</span><span class="badge badge--compact badge--offline">${sec.notes.length}</span>`;
      secEl.append(header);

      const list = document.createElement('div');
      list.className = 'item-list';
      list.innerHTML = sec.notes
        .map(
          (n) => `
          <div class="item-card">
            <div class="item-card__top">
              <span class="item-card__title">${escapeHtml(n.key)}</span>
              <span class="badge ${n.private ? 'badge--private' : 'badge--cloud'}">
                ${n.private ? 'Private · On device' : 'Synced'}
              </span>
            </div>
            <div class="item-card__body">${escapeHtml(n.value)}</div>
            ${
              n.tags?.length
                ? `<div class="item-card__meta">Tags: ${escapeHtml(n.tags.join(', '))}</div>`
                : ''
            }
          </div>`
        )
        .join('');
      secEl.append(list);
      groupsWrap.append(secEl);
    }

    memoryList.replaceChildren(groupsWrap);
  }
  renderHome();
}

async function refreshMemory() {
  if (spriteOnline) {
    try {
      syncedMemory = await spriteApi.listMemory();
    } catch {
      // keep existing syncedMemory
    }
  }
  renderMemoryList();
}

// --- Inbox View (List + Reader + Redacted Ask) ---
async function askAboutInboxMessage(msg) {
  if (!msg || isSending) return;
  let full = (msg.id && inboxDetailCache.get(msg.id)) || msg;
  if (spriteOnline && msg.id && !inboxDetailCache.has(msg.id) && !full.text) {
    try {
      const detail = await spriteApi.getInboxMessage(msg.id);
      if (detail) {
        inboxDetailCache.set(msg.id, detail);
        full = { ...msg, ...detail };
      }
    } catch {
      // fall back to summary preview
    }
  }
  const { prompt, mapping } = buildRedactedEmailPrompt(full);
  selectTab('chat');
  await submitChatPrompt(prompt, { initialRedactionMapping: mapping });
}

function renderInboxReader() {
  if (!inboxReaderEl) return;
  const selectedSummary =
    inboxState.messages.find((m) => m.id === inboxState.selectedId) || inboxState.messages[0];

  if (!selectedSummary) {
    renderEmptyState(inboxReaderEl, 'Select a message to read it here.');
    return;
  }

  const detail = inboxDetailCache.get(selectedSummary.id) || null;
  const merged = detail ? { ...selectedSummary, ...detail } : selectedSummary;

  inboxReaderEl.replaceChildren();

  const header = document.createElement('header');
  header.className = 'inbox-reader__header';

  const topRow = document.createElement('div');
  topRow.className = 'inbox-reader__top split-heading';

  const title = document.createElement('h3');
  title.className = 'inbox-reader__subject';
  title.textContent = merged.subject || '(No subject)';

  const actionsWrap = document.createElement('div');
  actionsWrap.className = 'inbox-reader__actions';

  const canReplyEmail =
    appSettings.showEmail !== false &&
    !inboxState.disabled &&
    toolsStatus?.send_email?.available !== false &&
    Boolean(merged.id);

  if (canReplyEmail) {
    const replyToggleBtn = document.createElement('button');
    replyToggleBtn.type = 'button';
    replyToggleBtn.className = 'btn-secondary btn-sm inbox-reply-toggle';
    replyToggleBtn.innerHTML = `${iconMarkup('mail', 15)}<span>${
      openInboxReplyId === merged.id ? 'Close reply' : 'Reply'
    }</span>`;
    replyToggleBtn.addEventListener('click', () => {
      openInboxReplyId = openInboxReplyId === merged.id ? null : merged.id;
      renderInboxReader();
    });
    actionsWrap.append(replyToggleBtn);
  }

  const askBtn = document.createElement('button');
  askBtn.type = 'button';
  askBtn.className = 'btn-primary btn-sm inbox-ask-btn';
  askBtn.innerHTML = `${iconMarkup('shield', 15)}<span>Ask about this</span>`;
  askBtn.addEventListener('click', () => askAboutInboxMessage(merged));
  actionsWrap.append(askBtn);

  topRow.append(title, actionsWrap);

  const meta = document.createElement('div');
  meta.className = 'inbox-reader__meta';
  const fromStr = merged.from ? `From ${merged.from}` : 'Household inbox';
  const timeStr = merged.timestamp
    ? new Date(merged.timestamp).toLocaleString([], {
        month: 'short',
        day: 'numeric',
        hour: 'numeric',
        minute: '2-digit',
      })
    : '';
  meta.innerHTML = `
    <span>${escapeHtml(fromStr)}</span>
    ${timeStr ? `<time datetime="${escapeHtml(merged.timestamp || '')}">${escapeHtml(timeStr)}</time>` : ''}
  `;

  header.append(topRow, meta);

  const body = document.createElement('div');
  body.className = 'inbox-reader__body';
  if (inboxState.readerLoading && !detail) {
    body.textContent = merged.preview
      ? `${merged.preview}\n\nLoading full message…`
      : 'Loading message…';
  } else {
    body.textContent = merged.text || merged.preview || '(Empty message body)';
  }

  inboxReaderEl.append(header, body);

  if (canReplyEmail && openInboxReplyId === merged.id) {
    const replyBox = document.createElement('div');
    replyBox.className = 'inbox-reply-box';

    const rLabel = document.createElement('label');
    rLabel.className = 'field-group';
    const rSpan = document.createElement('span');
    rSpan.textContent = 'Reply';
    const replyTextarea = document.createElement('textarea');
    replyTextarea.rows = 3;
    replyTextarea.placeholder = 'Write your reply…';
    rLabel.append(rSpan, replyTextarea);

    const statusMsg = document.createElement('p');
    statusMsg.className = 'tool-draft-card__status hidden';
    statusMsg.setAttribute('role', 'status');

    const replyActions = document.createElement('div');
    replyActions.className = 'tool-draft-card__actions';

    const cancelReplyBtn = document.createElement('button');
    cancelReplyBtn.type = 'button';
    cancelReplyBtn.className = 'btn-ghost btn-sm';
    cancelReplyBtn.textContent = 'Cancel';
    cancelReplyBtn.addEventListener('click', () => {
      openInboxReplyId = null;
      renderInboxReader();
    });

    const sendReplyBtn = document.createElement('button');
    sendReplyBtn.type = 'button';
    sendReplyBtn.className = 'btn-primary btn-sm';
    sendReplyBtn.innerHTML = `${iconMarkup('send', 14)}<span>Send</span>`;
    sendReplyBtn.addEventListener('click', async () => {
      const text = replyTextarea.value.trim();
      if (!text) {
        statusMsg.textContent = 'Enter a reply message before sending.';
        statusMsg.classList.remove('hidden');
        statusMsg.classList.add('tool-draft-card__status--error');
        return;
      }
      replyTextarea.disabled = true;
      cancelReplyBtn.disabled = true;
      sendReplyBtn.disabled = true;
      statusMsg.textContent = 'Sending reply…';
      statusMsg.classList.remove('hidden', 'tool-draft-card__status--error');

      try {
        await spriteApi.replyInbox(merged.id, {
          text,
          confirmed: true,
        });
        openInboxReplyId = null;
        renderInboxReader();
        showToast({ message: 'Reply sent.', durationMs: 3200 });
        void refreshTimeline();
      } catch (err) {
        if (err?.status === 403) {
          inboxState.disabled = true;
          openInboxReplyId = null;
          renderInboxView();
          renderHome();
          return;
        }
        replyTextarea.disabled = false;
        cancelReplyBtn.disabled = false;
        sendReplyBtn.disabled = false;
        statusMsg.textContent =
          err?.status === 404 || err?.status === 401
            ? 'Reply is unavailable on this server right now.'
            : err?.detail || err?.message || 'Could not send reply right now.';
        statusMsg.classList.remove('hidden');
        statusMsg.classList.add('tool-draft-card__status--error');
      }
    });

    replyActions.append(cancelReplyBtn, sendReplyBtn);
    replyBox.append(rLabel, statusMsg, replyActions);
    inboxReaderEl.append(replyBox);
    queueMicrotask(() => replyTextarea.focus());
  }
}

function renderInboxView() {
  if (!inboxStateEl || !inboxWorkspace || !inboxListEl) return;

  if (inboxAddressPill) {
    if (inboxState.address) {
      inboxAddressPill.textContent = inboxState.address;
      inboxAddressPill.classList.remove('hidden');
    } else {
      inboxAddressPill.classList.add('hidden');
    }
  }

  if (!spriteOnline && inboxState.messages.length === 0) {
    inboxWorkspace.classList.add('hidden');
    inboxStateEl.classList.remove('hidden');
    renderEmptyState(
      inboxStateEl,
      'Connect Sprite backend to check household mail.',
      true
    );
    return;
  }

  if (inboxState.disabled) {
    inboxWorkspace.classList.add('hidden');
    inboxStateEl.classList.remove('hidden');
    renderEmptyState(inboxStateEl, 'Email is turned off on this server.', true);
    return;
  }

  if (inboxState.loading && inboxState.messages.length === 0) {
    inboxWorkspace.classList.add('hidden');
    inboxStateEl.classList.remove('hidden');
    renderEmptyState(inboxStateEl, 'Checking household mail…');
    return;
  }

  if (inboxState.error && inboxState.messages.length === 0) {
    inboxWorkspace.classList.add('hidden');
    inboxStateEl.classList.remove('hidden');
    renderEmptyState(inboxStateEl, inboxState.error, true);
    return;
  }

  if (inboxState.messages.length === 0) {
    inboxSearch?.setCount(0, 0);
    inboxWorkspace.classList.add('hidden');
    inboxStateEl.classList.remove('hidden');
    renderEmptyState(inboxStateEl, 'Your household inbox is calm — no messages yet.', true);
    return;
  }

  const filteredMessages = filterInboxMessages(
    inboxState.messages,
    inboxSearch?.getQuery() || ''
  );
  inboxSearch?.setCount(filteredMessages.length, inboxState.messages.length);

  if (filteredMessages.length === 0) {
    inboxWorkspace.classList.add('hidden');
    inboxStateEl.classList.remove('hidden');
    renderEmptyState(inboxStateEl, 'No messages match your search.');
    return;
  }

  inboxStateEl.classList.add('hidden');
  inboxStateEl.replaceChildren();
  inboxWorkspace.classList.remove('hidden');

  if (
    !inboxState.selectedId ||
    !filteredMessages.some((m) => m.id === inboxState.selectedId)
  ) {
    inboxState.selectedId = filteredMessages[0]?.id || null;
  }

  inboxListEl.replaceChildren();
  filteredMessages.forEach((msg) => {
    const active = msg.id === inboxState.selectedId;
    const item = document.createElement('button');
    item.type = 'button';
    item.className = `inbox-item${active ? ' inbox-item--active' : ''}`;
    item.setAttribute('role', 'option');
    item.setAttribute('aria-selected', String(active));

    const sender = msg.from ? String(msg.from).split('<')[0].trim() || msg.from : 'Unknown sender';
    const rel = formatRelativeTime(msg.timestamp);
    const subj = msg.subject || '(No subject)';
    const preview = msg.preview || '';

    item.innerHTML = `
      <div class="inbox-item__top">
        <span class="inbox-item__from">${escapeHtml(sender)}</span>
        <time class="inbox-item__time" datetime="${escapeHtml(msg.timestamp || '')}">${escapeHtml(rel)}</time>
      </div>
      <div class="inbox-item__subject">${escapeHtml(subj)}</div>
      ${preview ? `<div class="inbox-item__preview">${escapeHtml(preview)}</div>` : ''}
    `;

    item.addEventListener('click', () => {
      if (msg.id) {
        selectInboxMessage(msg.id);
      }
    });
    inboxListEl.append(item);
  });

  renderInboxReader();
}

async function selectInboxMessage(id) {
  if (!id) return;
  inboxState.selectedId = id;
  if (inboxDetailCache.has(id)) {
    renderInboxView();
    return;
  }
  inboxState.readerLoading = true;
  renderInboxView();
  if (!spriteOnline) {
    inboxState.readerLoading = false;
    renderInboxReader();
    return;
  }
  try {
    const detail = await spriteApi.getInboxMessage(id);
    if (detail) {
      inboxDetailCache.set(id, detail);
    }
  } catch {
    // fallback to message preview already in list
  } finally {
    inboxState.readerLoading = false;
    renderInboxReader();
  }
}

async function refreshInbox() {
  if (!spriteOnline) {
    inboxState.loading = false;
    renderInboxView();
    renderHome();
    return;
  }
  inboxState.loading = true;
  inboxState.error = null;
  renderInboxView();
  try {
    const data = await spriteApi.getInbox();
    const messages = Array.isArray(data?.messages) ? data.messages : [];
    inboxState = {
      ...inboxState,
      loading: false,
      address: data?.address || null,
      messages,
      disabled: false,
      error: null,
      selectedId:
        inboxState.selectedId && messages.some((m) => m.id === inboxState.selectedId)
          ? inboxState.selectedId
          : messages[0]?.id || null,
    };
    renderInboxView();
    if (inboxState.selectedId && !inboxDetailCache.has(inboxState.selectedId)) {
      selectInboxMessage(inboxState.selectedId);
    }
  } catch (err) {
    inboxState = {
      ...inboxState,
      loading: false,
      disabled: err?.status === 403,
      error:
        err?.status === 403
          ? 'Email is turned off on this server.'
          : err?.detail || err?.message || 'Could not load inbox.',
    };
    renderInboxView();
  }
  renderHome();
}

// --- Reminders View (Search, Repeat chip, Cancel + Delivery History) ---
function renderReminderHistorySection() {
  if (!remindersHistoryEl) return;
  if (!spriteOnline || reminderRunsUnavailable || reminderRunsData.length === 0) {
    remindersHistoryEl.classList.add('hidden');
    remindersHistoryEl.replaceChildren();
    return;
  }

  remindersHistoryEl.classList.remove('hidden');
  remindersHistoryEl.replaceChildren();

  const header = document.createElement('div');
  header.className = 'reminders-history__header';
  const h3 = document.createElement('h3');
  h3.textContent = 'Delivery history';
  const refreshBtn = document.createElement('button');
  refreshBtn.type = 'button';
  refreshBtn.className = 'btn-secondary btn-sm';
  refreshBtn.innerHTML = `${iconMarkup('refresh', 14)}<span>Refresh</span>`;
  refreshBtn.addEventListener('click', () => refreshReminderRuns());
  header.append(h3, refreshBtn);

  const list = document.createElement('div');
  list.className = 'item-list';
  reminderRunsData.slice(0, 12).forEach((run) => {
    const card = document.createElement('div');
    card.className = 'item-card';
    const firedStr = run.fired_at ? new Date(run.fired_at).toLocaleString() : '';
    const statusText = run.delivered ? 'Delivered' : 'Fired';
    const channelText = run.channel ? ` · ${run.channel}` : '';
    card.innerHTML = `
      <div class="item-card__top">
        <span class="item-card__title">${escapeHtml(run.title || 'Reminder')}</span>
        <span class="badge ${run.delivered ? 'badge--on-device' : 'badge--offline'}">${escapeHtml(statusText)}</span>
      </div>
      <div class="item-card__meta">${escapeHtml(firedStr)}${escapeHtml(channelText)}</div>
    `;
    list.append(card);
  });

  remindersHistoryEl.append(header, list);
}

async function refreshReminderRuns() {
  if (!spriteOnline) {
    renderReminderHistorySection();
    return;
  }
  try {
    const runs = await spriteApi.listReminderRuns({ limit: 20 });
    reminderRunsData = Array.isArray(runs) ? runs : [];
    reminderRunsUnavailable = false;
  } catch {
    reminderRunsData = [];
    reminderRunsUnavailable = true;
  }
  renderReminderHistorySection();
}

function renderRemindersView() {
  if (!remindersList) return;
  if (!spriteOnline && remindersData.length === 0) {
    remindersSearch?.setCount(0, 0);
    renderEmptyState(remindersList, 'Connect Sprite backend to view & schedule reminders.');
    renderReminderHistorySection();
    return;
  }

  if (remindersData.length === 0) {
    remindersSearch?.setCount(0, 0);
    renderEmptyState(remindersList, 'No reminders scheduled yet.');
    renderReminderHistorySection();
    return;
  }

  const filtered = filterReminders(remindersData, remindersSearch?.getQuery() || '');
  remindersSearch?.setCount(filtered.length, remindersData.length);

  if (filtered.length === 0) {
    renderEmptyState(remindersList, 'No reminders match your search.');
    renderReminderHistorySection();
    return;
  }

  remindersList.replaceChildren();
  filtered.forEach((r) => {
    const card = document.createElement('div');
    card.className = 'item-card';

    const repeatLabel = formatRepeatLabel(r.repeat);
    const statusClass = r.status === 'cancelled' ? 'badge--offline' : 'badge--on-device';

    const top = document.createElement('div');
    top.className = 'item-card__top';
    top.innerHTML = `
      <span class="item-card__title">${escapeHtml(r.title)}</span>
      <div class="item-card__badges">
        ${
          repeatLabel
            ? `<span class="badge badge--private repeat-chip">${iconMarkup('repeat', 12)}<span>${escapeHtml(repeatLabel)}</span></span>`
            : ''
        }
        <span class="badge ${statusClass}">${escapeHtml(r.status || 'scheduled')}</span>
      </div>
    `;
    card.append(top);

    if (r.body) {
      const bodyEl = document.createElement('div');
      bodyEl.className = 'item-card__body';
      bodyEl.textContent = r.body;
      card.append(bodyEl);
    }

    const footer = document.createElement('div');
    footer.className = 'item-card__footer';

    const meta = document.createElement('div');
    meta.className = 'item-card__meta';
    meta.textContent = `Due: ${new Date(r.due_at).toLocaleString()}`;

    const actions = document.createElement('div');
    actions.className = 'reminder-card__actions';

    if (r.id && spriteOnline) {
      const historyBtn = document.createElement('button');
      historyBtn.type = 'button';
      historyBtn.className = 'btn-ghost btn-sm';
      const isExpanded = reminderRunsById.has(r.id);
      historyBtn.innerHTML = `${iconMarkup('history', 14)}<span>${isExpanded ? 'Hide history' : 'History'}</span>`;
      historyBtn.addEventListener('click', async () => {
        if (reminderRunsById.has(r.id)) {
          reminderRunsById.delete(r.id);
          renderRemindersView();
          return;
        }
        historyBtn.disabled = true;
        try {
          const runs = await spriteApi.listReminderRuns(r.id, { limit: 10 });
          reminderRunsById.set(r.id, Array.isArray(runs) ? runs : []);
        } catch {
          reminderRunsById.set(r.id, []);
        }
        renderRemindersView();
      });
      actions.append(historyBtn);

      if (r.status !== 'cancelled') {
        const cancelBtn = document.createElement('button');
        cancelBtn.type = 'button';
        cancelBtn.className = 'btn-secondary btn-sm';
        cancelBtn.textContent = 'Cancel';
        cancelBtn.addEventListener('click', async () => {
          cancelBtn.disabled = true;
          try {
            const res = await spriteApi.cancelReminder(r.id);
            await Promise.all([refreshReminders(), refreshTimeline()]);
            showToast({
              message: `Cancelled "${r.title}"`,
              checkpointId: res?.checkpoint_id || null,
              onUndone: () => refreshReminders(),
            });
          } catch {
            cancelBtn.disabled = false;
          }
        });
        actions.append(cancelBtn);
      }
    }

    footer.append(meta, actions);
    card.append(footer);

    if (r.id && reminderRunsById.has(r.id)) {
      const runs = reminderRunsById.get(r.id) || [];
      const runsBox = document.createElement('div');
      runsBox.className = 'reminder-runs-inline';
      if (runs.length === 0) {
        runsBox.textContent = 'No delivery history for this reminder yet.';
      } else {
        runs.forEach((run) => {
          const row = document.createElement('div');
          const when = run.fired_at ? new Date(run.fired_at).toLocaleString() : 'Fired';
          const status = run.delivered ? 'delivered' : 'fired';
          row.textContent = `${when} · ${status}${run.channel ? ` (${run.channel})` : ''}`;
          runsBox.append(row);
        });
      }
      card.append(runsBox);
    }

    remindersList.append(card);
  });

  renderReminderHistorySection();
}

async function refreshReminders() {
  if (!spriteOnline) {
    renderRemindersView();
    renderHome();
    return;
  }
  try {
    const reminders = await spriteApi.listReminders();
    remindersData = Array.isArray(reminders) ? reminders : [];
    renderRemindersView();
    void refreshReminderRuns();
  } catch (err) {
    renderEmptyState(remindersList, err.message);
  }
  renderHome();
}

async function refreshTimeline() {
  if (!spriteOnline) {
    renderEmptyState(
      timelineList,
      'Connect Sprite backend to view timeline checkpoints.',
      true
    );
    return;
  }
  try {
    const events = await spriteApi.listTimeline(30);
    if (events.length === 0) {
      renderEmptyState(timelineList, 'No timeline checkpoints yet.', true);
      return;
    }
    timelineList.innerHTML = events
      .map(
        (ev) => `
        <div class="item-card">
          <div class="item-card__top">
            <span class="item-card__title">${escapeHtml(ev.summary || `${ev.action} ${ev.entity_type}`)}</span>
            ${
              ev.undone
                ? `<span class="badge badge--offline">Undone</span>`
                : `<button type="button" class="btn-secondary btn-sm undo-btn" data-id="${escapeHtml(ev.id)}">Undo</button>`
            }
          </div>
          <div class="item-card__meta">${escapeHtml(ev.entity_type)} · ${escapeHtml(new Date(ev.created_at).toLocaleString())}</div>
        </div>`
      )
      .join('');

    timelineList.querySelectorAll('.undo-btn').forEach((btn) => {
      btn.addEventListener('click', async () => {
        btn.disabled = true;
        try {
          await spriteApi.undoCheckpoint(btn.dataset.id);
          await Promise.all([
            refreshArtifacts(),
            refreshMemory(),
            refreshReminders(),
            refreshSkills(),
            refreshTimeline(),
            threadsController?.refreshThreads(),
            goalsFeedController?.refreshGoals(),
          ]);
        } catch (err) {
          showToast({ message: `Undo failed: ${err.message}`, durationMs: 4500 });
          btn.disabled = false;
        }
      });
    });
  } catch (err) {
    renderEmptyState(timelineList, err.message);
  }
}

// --- Skills View (Search, New / Edit / Delete / Try it) ---
function renderSkillEditor() {
  if (!skillFormWrap) return;
  if (!editingSkill) {
    skillFormWrap.classList.add('hidden');
    skillFormWrap.replaceChildren();
    return;
  }

  const existing = editingSkill.skill || null;
  skillFormWrap.classList.remove('hidden');
  skillFormWrap.replaceChildren();

  const form = document.createElement('form');
  form.className = 'card-form card skill-editor-card';

  const heading = document.createElement('h3');
  heading.style.margin = '0';
  heading.textContent = existing ? 'Edit custom skill' : 'New custom skill';

  const row = document.createElement('div');
  row.className = 'form-row';

  const titleLabel = document.createElement('label');
  titleLabel.className = 'field-group';
  titleLabel.innerHTML = '<span>Title</span>';
  const titleInput = document.createElement('input');
  titleInput.type = 'text';
  titleInput.name = 'title';
  titleInput.placeholder = 'e.g. Sunday meal prep';
  titleInput.maxLength = 120;
  titleInput.required = true;
  titleInput.value = String(existing?.title || existing?.name || '');
  titleLabel.append(titleInput);

  const descLabel = document.createElement('label');
  descLabel.className = 'field-group';
  descLabel.innerHTML = '<span>Description</span>';
  const descInput = document.createElement('input');
  descInput.type = 'text';
  descInput.name = 'description';
  descInput.placeholder = 'Short summary of when to use it';
  descInput.maxLength = 280;
  descInput.value = String(existing?.description || '');
  descLabel.append(descInput);

  row.append(titleLabel, descLabel);

  const promptLabel = document.createElement('label');
  promptLabel.className = 'field-group';
  promptLabel.innerHTML = '<span>Playbook prompt</span>';
  const promptInput = document.createElement('textarea');
  promptInput.name = 'markdown';
  promptInput.rows = 4;
  promptInput.placeholder = 'Write the prompt or instructions to prefill in Chat…';
  promptInput.required = true;
  promptInput.value = String(existing?.markdown ?? existing?.prompt ?? '');
  promptLabel.append(promptInput);

  const statusMsg = document.createElement('p');
  statusMsg.className = 'tool-draft-card__status hidden';
  statusMsg.setAttribute('role', 'status');

  const footer = document.createElement('div');
  footer.className = 'form-footer form-footer--end';

  const cancelBtn = document.createElement('button');
  cancelBtn.type = 'button';
  cancelBtn.className = 'btn-ghost btn-sm';
  cancelBtn.textContent = 'Cancel';
  cancelBtn.addEventListener('click', () => {
    editingSkill = null;
    renderSkillEditor();
  });

  const saveBtn = document.createElement('button');
  saveBtn.type = 'submit';
  saveBtn.className = 'btn-primary btn-sm';
  saveBtn.textContent = existing ? 'Save changes' : 'Create skill';

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const title = titleInput.value.trim();
    const description = descInput.value.trim();
    const markdown = promptInput.value.trim();
    if (!title || !markdown) return;

    saveBtn.disabled = true;
    cancelBtn.disabled = true;
    statusMsg.classList.add('hidden');

    try {
      const res = existing?.id
        ? await spriteApi.updateSkill(existing.id, { title, description, markdown })
        : await spriteApi.createSkill({ title, description, markdown });
      editingSkill = null;
      renderSkillEditor();
      await Promise.all([refreshSkills(), refreshTimeline()]);
      showToast({
        message: existing ? `Updated "${title}"` : `Created skill "${title}"`,
        checkpointId: res?.checkpoint_id || null,
        onUndone: () => refreshSkills(),
      });
    } catch (err) {
      saveBtn.disabled = false;
      cancelBtn.disabled = false;
      statusMsg.textContent =
        err?.status === 404 || err?.status === 401
          ? 'Custom skills require a connected Sprite backend.'
          : err?.detail || err?.message || 'Could not save skill right now.';
      statusMsg.classList.remove('hidden');
      statusMsg.classList.add('tool-draft-card__status--error');
    }
  });

  footer.append(cancelBtn, saveBtn);
  form.append(heading, row, promptLabel, statusMsg, footer);
  skillFormWrap.append(form);
  queueMicrotask(() => titleInput.focus());
}

function renderSkillsGrid() {
  if (!skillsGrid) return;
  if (newSkillBtn) {
    newSkillBtn.classList.toggle('hidden', !spriteOnline);
  }
  if (skillsData.length === 0) {
    skillsSearch?.setCount(0, 0);
    renderEmptyState(
      skillsGrid,
      spriteOnline
        ? 'No household playbooks available right now.'
        : 'Connect Sprite backend to browse reusable household playbooks.',
      true
    );
    return;
  }

  const filtered = filterSkills(skillsData, skillsSearch?.getQuery() || '');
  skillsSearch?.setCount(filtered.length, skillsData.length);

  if (filtered.length === 0) {
    renderEmptyState(skillsGrid, 'No playbooks match your search.');
    return;
  }

  skillsGrid.replaceChildren();
  filtered.forEach((skill) => {
    const card = document.createElement('article');
    card.className = 'skill-card card';

    const top = document.createElement('div');
    top.className = 'skill-card__top';

    const iconBox = document.createElement('span');
    iconBox.className = 'home-card-icon';
    iconBox.append(createIcon(skill.icon || 'skill', 19));

    const badges = document.createElement('div');
    badges.className = 'skill-card__badges';
    if (skill.builtin === false) {
      const cb = document.createElement('span');
      cb.className = 'badge badge--on-device';
      cb.textContent = 'Custom';
      badges.append(cb);
    }
    if (skill.sensitivity === 'high') {
      const b = document.createElement('span');
      b.className = 'badge badge--private';
      b.textContent = 'Private / Redacted';
      badges.append(b);
    } else {
      const b = document.createElement('span');
      b.className = 'badge badge--cloud';
      b.textContent = 'Smart hybrid';
      badges.append(b);
    }
    if (Array.isArray(skill.tools) && skill.tools.length > 0) {
      skill.tools.forEach((toolName) => {
        const tb = document.createElement('span');
        tb.className = 'badge badge--offline';
        tb.textContent = toolName === 'web_search' ? 'Web search' : toolName === 'draft_email' ? 'Email draft' : toolName;
        badges.append(tb);
      });
    }

    top.append(iconBox, badges);

    const skillTitle = skill.title || skill.name || skill.id || 'Playbook';
    const skillPrompt = skill.prompt ?? skill.markdown ?? '';

    const heading = document.createElement('h3');
    heading.className = 'skill-card__title';
    heading.textContent = skillTitle;

    const desc = document.createElement('p');
    desc.className = 'skill-card__desc';
    desc.textContent = skill.description || '';

    const footer = document.createElement('div');
    footer.className = 'skill-card__footer';

    const manageWrap = document.createElement('div');
    manageWrap.className = 'skill-card__actions';

    if (skill.builtin === false && skill.id && spriteOnline) {
      const editBtn = document.createElement('button');
      editBtn.type = 'button';
      editBtn.className = 'btn-ghost btn-sm';
      editBtn.innerHTML = `${iconMarkup('edit', 14)}<span>Edit</span>`;
      editBtn.addEventListener('click', () => {
        editingSkill = { mode: 'edit', skill };
        renderSkillEditor();
      });

      const delBtn = document.createElement('button');
      delBtn.type = 'button';
      delBtn.className = 'btn-ghost btn-sm';
      delBtn.innerHTML = `${iconMarkup('trash', 14)}<span>Delete</span>`;
      delBtn.addEventListener('click', async () => {
        delBtn.disabled = true;
        try {
          const res = await spriteApi.deleteSkill(skill.id);
          if (editingSkill?.skill?.id === skill.id) {
            editingSkill = null;
            renderSkillEditor();
          }
          await Promise.all([refreshSkills(), refreshTimeline()]);
          showToast({
            message: `Deleted skill "${skillTitle}"`,
            checkpointId: res?.checkpoint_id || null,
            onUndone: () => refreshSkills(),
          });
        } catch {
          delBtn.disabled = false;
        }
      });

      manageWrap.append(editBtn, delBtn);
    }

    const tryBtn = document.createElement('button');
    tryBtn.type = 'button';
    tryBtn.className = 'btn-primary btn-sm skill-run-btn';
    tryBtn.innerHTML = `${iconMarkup('play', 14)}<span>Try it</span>`;
    tryBtn.addEventListener('click', () => {
      if (threadsController) {
        void threadsController.startSkillThread({
          title: skillTitle,
          prompt: skillPrompt,
        });
      } else {
        openChatWithPrompt(skillPrompt);
      }
    });

    footer.append(manageWrap, tryBtn);
    card.append(top, heading, desc, footer);
    skillsGrid.append(card);
  });
}

async function refreshSkills() {
  if (!spriteOnline) {
    renderSkillsGrid();
    return;
  }
  try {
    const list = await spriteApi.getSkills();
    skillsData = Array.isArray(list) ? list : [];
  } catch {
    // keep existing skillsData if any
  }
  renderSkillsGrid();
}

// --- Artifacts View (List + Markdown Preview) ---
function renderArtifactsPreview() {
  if (!artifactsPreviewEl) return;
  const selected =
    artifactsData.find((a) => a.id === selectedArtifactId) || artifactsData[0] || null;
  if (!selected) {
    renderEmptyState(artifactsPreviewEl, 'Select a saved item to preview it.');
    return;
  }

  artifactsPreviewEl.replaceChildren();

  const header = document.createElement('header');
  header.className = 'artifact-preview__header split-heading';

  const titleGroup = document.createElement('div');
  titleGroup.className = 'artifact-preview__heading';

  const title = document.createElement('h3');
  title.className = 'artifact-preview__title';
  title.textContent = selected.title || 'Saved work';

  const meta = document.createElement('div');
  meta.className = 'artifact-preview__meta';
  const kindLabel = selected.kind || 'note';
  const createdStr = selected.created_at
    ? new Date(selected.created_at).toLocaleString([], {
        month: 'short',
        day: 'numeric',
        hour: 'numeric',
        minute: '2-digit',
      })
    : '';
  meta.innerHTML = `
    <span class="badge badge--private">${escapeHtml(kindLabel)}</span>
    ${createdStr ? `<time datetime="${escapeHtml(selected.created_at || '')}">${escapeHtml(createdStr)}</time>` : ''}
  `;
  titleGroup.append(title, meta);

  const copyBtn = document.createElement('button');
  copyBtn.type = 'button';
  copyBtn.className = 'btn-secondary btn-sm';
  copyBtn.innerHTML = `${iconMarkup('copy', 14)}<span>Copy</span>`;
  copyBtn.addEventListener('click', async () => {
    await copyTextToClipboard(selected.content || '');
    showToast({ message: 'Copied artifact to clipboard.', durationMs: 2500 });
  });

  header.append(titleGroup, copyBtn);

  const body = document.createElement('div');
  body.className = 'artifact-preview__body msg__body';
  body.innerHTML = renderMarkdown(selected.content || '');

  artifactsPreviewEl.append(header, body);
}

function renderArtifactsView() {
  if (!artifactsStateEl || !artifactsWorkspace || !artifactsListEl) return;

  if (!spriteOnline && artifactsData.length === 0) {
    artifactsWorkspace.classList.add('hidden');
    artifactsStateEl.classList.remove('hidden');
    renderEmptyState(
      artifactsStateEl,
      'Connect Sprite backend to view saved plans and notes.',
      true
    );
    return;
  }

  if (artifactsData.length === 0) {
    artifactsWorkspace.classList.add('hidden');
    artifactsStateEl.classList.remove('hidden');
    renderEmptyState(
      artifactsStateEl,
      'No saved work yet. Click Save under a non-private Chat reply to keep it here.',
      true
    );
    return;
  }

  artifactsStateEl.classList.add('hidden');
  artifactsStateEl.replaceChildren();
  artifactsWorkspace.classList.remove('hidden');

  if (!selectedArtifactId || !artifactsData.some((a) => a.id === selectedArtifactId)) {
    selectedArtifactId = artifactsData[0]?.id || null;
  }

  artifactsListEl.replaceChildren();
  artifactsData.forEach((art) => {
    const active = art.id === selectedArtifactId;
    const item = document.createElement('button');
    item.type = 'button';
    item.className = `artifact-item${active ? ' artifact-item--active' : ''}`;
    item.setAttribute('role', 'option');
    item.setAttribute('aria-selected', String(active));

    const rel = formatRelativeTime(art.created_at);
    item.innerHTML = `
      <div class="artifact-item__top">
        <span class="badge badge--compact badge--private">${escapeHtml(art.kind || 'note')}</span>
        <time class="artifact-item__time" datetime="${escapeHtml(art.created_at || '')}">${escapeHtml(rel)}</time>
      </div>
      <div class="artifact-item__title">${escapeHtml(art.title || 'Saved note')}</div>
    `;
    item.addEventListener('click', () => {
      selectedArtifactId = art.id;
      renderArtifactsView();
    });
    artifactsListEl.append(item);
  });

  renderArtifactsPreview();
}

async function refreshArtifacts() {
  if (!spriteOnline) {
    renderArtifactsView();
    return;
  }
  try {
    const list = await spriteApi.listArtifacts();
    artifactsData = Array.isArray(list) ? list : [];
  } catch {
    // keep current artifactsData
  }
  renderArtifactsView();
}

function renderRoutingStats(remoteStats) {
  latestRemoteRoutingStats = remoteStats || null;
  const eff = getEffectiveRoutingStats(remoteStats);

  const cards = [
    { label: 'Total Requests', value: eff.total_requests },
    { label: 'On Device', value: eff.on_device + eff.offline_fallback },
    { label: 'Cloud', value: eff.cloud },
    { label: 'Redacted → Cloud', value: eff.redacted_cloud },
    { label: 'Tokens Kept Local', value: eff.tokens_kept_local },
    { label: 'Avg Latency (ms)', value: eff.avg_latency_ms },
  ];

  const emptyRoutingBanner =
    eff.total_requests === 0
      ? `<div class="empty-state"><p style="margin:0">No routed turns recorded yet — send a message in Chat to see live hybrid routing telemetry.</p></div>`
      : '';

  routingStatsEl.innerHTML =
    emptyRoutingBanner +
    cards
      .map(
        (c) => `
      <div class="stat-card">
        <div class="stat-card__label">${escapeHtml(c.label)}</div>
        <div class="stat-card__value">${escapeHtml(c.value)}</div>
      </div>`
      )
      .join('');

  renderHome();
}

async function refreshRoutingStats() {
  if (spriteOnline) {
    try {
      const remote = await spriteApi.getRouteLog();
      renderRoutingStats(remote);
      return;
    } catch {
      // fall through to local session stats
    }
  }
  renderRoutingStats(null);
}

// --- Navigation, Mobile Drawer, More Sheet & Settings View ---
function selectTab(rawTarget) {
  if (!rawTarget || !(rawTarget in VIEW_TITLES)) return;
  const target = rawTarget === 'inbox' && !appSettings.showEmail ? 'home' : rawTarget;
  currentView = target;

  document.querySelectorAll('[data-view], .tab').forEach((b) => {
    const btnView = b.dataset.view || b.dataset.tab;
    const active = btnView === target;
    b.classList.toggle('tab--active', active);
    if (b.getAttribute('role') === 'tab') {
      b.setAttribute('aria-selected', String(active));
    }
    if (active) {
      b.setAttribute('aria-current', 'page');
    } else {
      b.removeAttribute('aria-current');
    }
  });

  if (openMoreBtn) {
    const isMoreView = MORE_VIEWS.has(target);
    openMoreBtn.classList.toggle('tab--active', isMoreView);
    if (isMoreView) {
      openMoreBtn.setAttribute('aria-current', 'page');
    } else {
      openMoreBtn.removeAttribute('aria-current');
    }
  }

  document.querySelectorAll('.tab-pane').forEach((pane) => {
    const isActivePane = pane.id === `tab-${target}` || pane.id === `${target}-view`;
    pane.classList.toggle('tab-pane--active', isActivePane);
  });
  if (viewTitle) {
    viewTitle.textContent = VIEW_TITLES[target] || 'Hearth';
  }
  if (workspaceDrawer?.open) {
    workspaceDrawer.close();
  }
  if (moreSheet?.open) {
    moreSheet.close();
  }

  if (target === 'home') renderHome();
  if (target === 'inbox') refreshInbox();
  if (target === 'reminders') refreshReminders();
  if (target === 'memory') renderMemoryList();
  if (target === 'timeline') refreshTimeline();
  if (target === 'skills') refreshSkills();
  if (target === 'artifacts') refreshArtifacts();
  if (target === 'settings') {
    syncSettingsView();
    refreshRoutingStats();
  }
}

function openSettingsView() {
  selectTab('settings');
}

if (openMenuBtn && workspaceDrawer) {
  openMenuBtn.addEventListener('click', () => {
    if (typeof workspaceDrawer.showModal === 'function') {
      workspaceDrawer.showModal();
      openMenuBtn.setAttribute('aria-expanded', 'true');
    }
  });

  workspaceDrawer.addEventListener('close', () => {
    openMenuBtn.setAttribute('aria-expanded', 'false');
  });

  workspaceDrawer.addEventListener('click', (e) => {
    if (e.target === workspaceDrawer) {
      workspaceDrawer.close();
    }
  });
}

if (openMoreBtn && moreSheet) {
  openMoreBtn.addEventListener('click', () => {
    updateSidebarMode();
    if (typeof moreSheet.showModal === 'function') {
      moreSheet.showModal();
      openMoreBtn.setAttribute('aria-expanded', 'true');
    }
  });

  moreSheet.addEventListener('close', () => {
    openMoreBtn.setAttribute('aria-expanded', 'false');
  });

  moreSheet.addEventListener('click', (e) => {
    if (e.target === moreSheet) {
      moreSheet.close();
    }
  });
}

document.querySelectorAll('.settings-trigger').forEach((btn) => {
  if (!btn.dataset.view) {
    btn.addEventListener('click', openSettingsView);
  }
});
if (openSettingsBtn && !openSettingsBtn.dataset.view) {
  openSettingsBtn.addEventListener('click', openSettingsView);
}
if (drawerSettingsBtn && !drawerSettingsBtn.dataset.view) {
  drawerSettingsBtn.addEventListener('click', openSettingsView);
}
moreSettingsBtn?.addEventListener('click', openSettingsView);

document.addEventListener('click', (e) => {
  closeAllHomeMenus();
  const viewTrigger = e.target?.closest?.('[data-view]');
  if (viewTrigger && !viewTrigger.dataset.navBound && viewTrigger.dataset.view) {
    selectTab(viewTrigger.dataset.view);
  }
});

document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape') {
    closeAllHomeMenus();
    return;
  }
  if (!shouldFocusSearchOnSlash(e)) return;
  if (currentView === 'reminders' && remindersSearch) {
    e.preventDefault();
    remindersSearch.focus();
  } else if (currentView === 'inbox' && appSettings.showEmail && inboxSearch) {
    e.preventDefault();
    inboxSearch.focus();
  } else if (currentView === 'skills' && skillsSearch) {
    e.preventDefault();
    skillsSearch.focus();
  } else if (currentView === 'chat' && threadsController) {
    e.preventDefault();
    threadsController.focusSearch();
  }
});

// --- Event Listeners ---
homeRefreshBtn?.addEventListener('click', () => {
  refreshOnDeviceChip();
  if (spriteOnline) {
    Promise.all([
      refreshMemory(),
      refreshReminders(),
      refreshRoutingStats(),
      refreshWeather(),
      goalsFeedController?.refreshGoals(),
      goalsFeedController?.refreshFeed(),
      ...(appSettings.showEmail ? [refreshInbox()] : []),
    ]);
  } else {
    checkSpriteHealth();
  }
});

onDeviceChip?.addEventListener('click', () => {
  const willShow = onDeviceHint.classList.contains('hidden');
  onDeviceHint.classList.toggle('hidden', !willShow);
  onDeviceChip.setAttribute('aria-expanded', String(willShow));
});

dismissHintBtn?.addEventListener('click', () => {
  onDeviceHint.classList.add('hidden');
  onDeviceChip.setAttribute('aria-expanded', 'false');
});

keepOnDeviceToggle?.addEventListener('change', () => {
  applyKeepOnDeviceSetting(keepOnDeviceToggle.checked, { persist: true });
});

settingsRoutingSelect?.addEventListener('change', () => {
  applyKeepOnDeviceSetting(settingsRoutingSelect.value === 'keep_on_device', {
    persist: true,
  });
});

weatherModeLocationRadio?.addEventListener('change', () => {
  if (!weatherModeLocationRadio.checked) return;
  appSettings = saveSettings({ weatherMode: 'location' });
  settingsWeatherError?.classList.add('hidden');
  settingsWeatherResolved?.classList.add('hidden');
  refreshWeather({ forceGeo: false });
});

weatherModeCityRadio?.addEventListener('change', () => {
  if (!weatherModeCityRadio.checked) return;
  settingsWeatherError?.classList.add('hidden');
  if (appSettings.lat !== null && appSettings.lon !== null) {
    appSettings = saveSettings({ weatherMode: 'city' });
    if (settingsWeatherResolved && appSettings.city) {
      settingsWeatherResolved.textContent = appSettings.city;
      settingsWeatherResolved.classList.remove('hidden');
    }
    refreshWeather();
  } else {
    settingsWeatherCityInput?.focus();
  }
});

settingsWeatherForm?.addEventListener('submit', async (e) => {
  e.preventDefault();
  const rawCity = settingsWeatherCityInput?.value.trim() || '';
  if (weatherModeCityRadio) {
    weatherModeCityRadio.checked = true;
  }
  if (!rawCity) {
    if (settingsWeatherError) {
      settingsWeatherError.textContent = 'Enter a city name to look up.';
      settingsWeatherError.classList.remove('hidden');
    }
    return;
  }

  if (settingsWeatherError) {
    settingsWeatherError.textContent = '';
    settingsWeatherError.classList.add('hidden');
  }
  if (settingsWeatherSaveBtn) {
    settingsWeatherSaveBtn.disabled = true;
    settingsWeatherSaveBtn.textContent = 'Saving…';
  }

  try {
    const resolved = await geocodeCity(rawCity);
    if (!resolved) {
      if (settingsWeatherError) {
        settingsWeatherError.textContent = 'No matching city found. Try another city name.';
        settingsWeatherError.classList.remove('hidden');
      }
      return;
    }

    appSettings = saveSettings({
      weatherMode: 'city',
      city: resolved.city,
      lat: resolved.lat,
      lon: resolved.lon,
    });
    if (weatherModeCityRadio) {
      weatherModeCityRadio.checked = true;
    }
    if (settingsWeatherResolved) {
      settingsWeatherResolved.textContent = resolved.label;
      settingsWeatherResolved.classList.remove('hidden');
    }
    weatherState = {
      ...weatherState,
      locationLabel: resolved.label,
      coords: { lat: resolved.lat, lon: resolved.lon },
    };
    await refreshWeather();
  } catch (err) {
    if (settingsWeatherError) {
      settingsWeatherError.textContent =
        err?.message || 'Could not look up that city right now.';
      settingsWeatherError.classList.remove('hidden');
    }
  } finally {
    if (settingsWeatherSaveBtn) {
      settingsWeatherSaveBtn.disabled = false;
      settingsWeatherSaveBtn.textContent = 'Save';
    }
  }
});

settingsShowEmailCheckbox?.addEventListener('change', () => {
  appSettings = saveSettings({ showEmail: settingsShowEmailCheckbox.checked });
  applyEmailVisibility();
  if (appSettings.showEmail && spriteOnline && inboxState.messages.length === 0) {
    refreshInbox();
  }
});

settingsFeedForm?.addEventListener('submit', async (e) => {
  e.preventDefault();
  const topics = normalizeFeedTopics(settingsFeedTopicsInput?.value || '');
  appSettings = saveSettings({ feedTopics: topics });
  if (settingsFeedTopicsInput) {
    settingsFeedTopicsInput.value = topics.join(', ');
  }
  if (settingsFeedSaved) {
    settingsFeedSaved.textContent = `Saved: ${topics.join(' · ')}`;
    settingsFeedSaved.classList.remove('hidden');
  }
  if (spriteOnline) {
    await goalsFeedController?.refreshFeed();
  } else {
    renderHome();
  }
});

newSkillBtn?.addEventListener('click', () => {
  editingSkill = editingSkill?.mode === 'new' ? null : { mode: 'new', skill: null };
  renderSkillEditor();
});

document.querySelectorAll('.sample-chip').forEach((chip) => {
  chip.addEventListener('click', () => {
    chatInput.value = chip.dataset.prompt || '';
    resizeChatInput();
    chatInput.focus();
    updateEmberState('listening', { gaze: 0.2, revertAfterMs: 1650 });
  });
});

new Set([
  ...document.querySelectorAll('[data-view]'),
  ...document.querySelectorAll('.tab'),
]).forEach((navBtn) => {
  navBtn.dataset.navBound = 'true';
  navBtn.addEventListener('click', () => {
    const view = navBtn.dataset.view || navBtn.dataset.tab;
    if (view) {
      selectTab(view);
    }
  });
});

chatInput.addEventListener('input', () => {
  resizeChatInput();
  const len = chatInput.value.length;
  const gaze = len ? Math.max(-1, Math.min(1, (len % 28) / 14 - 1)) : 0;
  updateEmberState('listening', { gaze, revertAfterMs: 1650 });
});

chatForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  const prompt = chatInput.value.trim();
  if (!prompt || isSending) return;

  chatInput.value = '';
  resizeChatInput();
  await submitChatPrompt(prompt);
});

chatInput.addEventListener('keydown', (e) => {
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault();
    chatForm.requestSubmit();
  }
});

memoryForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  const key = memKey.value.trim();
  const value = memValue.value.trim();
  const kind = normalizeMemoryKind(memKind?.value || 'note');
  const tags = memTags.value
    .split(',')
    .map((t) => t.trim())
    .filter(Boolean);
  const isPrivate = memPrivate.checked;
  if (!key || !value) return;

  if (isPrivate) {
    const updated = privateMemory.filter((n) => n.key !== key);
    updated.unshift({ key, value, kind, tags, updated_at: new Date().toISOString() });
    savePrivateMemory(updated);
    renderMemoryList();
    updateEmberState('remembering', { revertAfterMs: 1500 });
    showToast({ message: `Saved private note "${key}" on this device.`, durationMs: 3200 });
  } else {
    try {
      const saved = await spriteApi.putMemory({ key, value, tags, kind, private: false });
      await Promise.all([refreshMemory(), refreshTimeline()]);
      updateEmberState('remembering', { revertAfterMs: 1500 });
      showToast({
        message: `Synced note "${key}"`,
        checkpointId: saved?.checkpoint_id || null,
      });
    } catch (err) {
      showToast({
        message: `Could not sync note: ${err?.detail || err?.message || 'Sprite offline'}`,
        durationMs: 4500,
      });
      return;
    }
  }

  memKey.value = '';
  memValue.value = '';
  if (memKind) memKind.value = 'note';
  memTags.value = '';
  memPrivate.checked = false;
});

reminderForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  const title = remTitle.value.trim();
  const body = remBody.value.trim();
  const dueLocal = remDue.value;
  const repeat = remRepeat ? remRepeat.value || 'none' : 'none';
  if (!title || !dueLocal) return;

  try {
    const dueIso = new Date(dueLocal).toISOString();
    const created = await spriteApi.createReminder({
      title,
      body,
      due_at: dueIso,
      repeat,
    });
    remTitle.value = '';
    remBody.value = '';
    if (remRepeat) remRepeat.value = 'none';
    await Promise.all([refreshReminders(), refreshTimeline()]);
    showToast({
      message: `Scheduled "${title}"`,
      checkpointId: created?.checkpoint_id || null,
    });
  } catch (err) {
    showToast({
      message: `Could not schedule reminder: ${err?.detail || err?.message || 'Sprite offline'}`,
      durationMs: 4500,
    });
  }
});

refreshInboxBtn?.addEventListener('click', refreshInbox);
refreshTimelineBtn?.addEventListener('click', refreshTimeline);
refreshSkillsBtn?.addEventListener('click', refreshSkills);
refreshArtifactsBtn?.addEventListener('click', refreshArtifacts);
refreshRoutingBtn?.addEventListener('click', refreshRoutingStats);

window.addEventListener('online', () => {
  updateOnlineStatus();
  checkSpriteHealth();
});
window.addEventListener('offline', updateOnlineStatus);

// --- Boot ---
function initDefaultDueTime() {
  const inOneHour = new Date(Date.now() + 60 * 60 * 1000);
  inOneHour.setMinutes(inOneHour.getMinutes() - inOneHour.getTimezoneOffset());
  remDue.value = inOneHour.toISOString().slice(0, 16);
}

function initParityControllers() {
  remindersSearch = mountListSearchBar({
    container: remindersSearchEl,
    label: 'Search reminders',
    onChange: () => renderRemindersView(),
  });
  inboxSearch = mountListSearchBar({
    container: inboxSearchEl,
    label: 'Search inbox',
    onChange: () => renderInboxView(),
  });
  skillsSearch = mountListSearchBar({
    container: skillsSearchEl,
    label: 'Search playbooks',
    onChange: () => renderSkillsGrid(),
  });

  goalsFeedController = createGoalsFeedController({
    spriteApi,
    isSpriteOnline: () => spriteOnline,
    getSettings: () => appSettings,
    showToast,
    refreshTimeline,
    openSettingsFeed: () => {
      selectTab('settings');
      settingsFeedTopicsInput?.focus();
    },
    openChatWithPrompt,
    onStateChange: () => renderHome(),
  });

  threadsController = createThreadsController({
    spriteApi,
    isSpriteOnline: () => spriteOnline,
    getFirebaseContext,
    sidebarContainer: sidebarThreadsEl,
    drawerContainer: drawerThreadsEl,
    threadTitleEl,
    chatViewEl: chatView,
    chatMessagesEl: chatMessages,
    openChatSearchBtn,
    chatFindBar,
    chatSearchInput,
    chatSearchCount,
    closeChatSearchBtn,
    selectChatTab: () => selectTab('chat'),
    prefillComposer: (text) => {
      chatInput.value = text;
      resizeChatInput();
      chatInput.focus();
    },
    renderStoredMessages,
    clearChatTranscript,
    showToast,
    refreshTimeline,
  });
}

async function boot() {
  mountIcons();
  initParityControllers();
  initEmberMascots();
  initDefaultDueTime();
  applyKeepOnDeviceSetting(appSettings.keepOnDevice, { persist: false });
  applyEmailVisibility();
  syncSettingsView();
  updateOnlineStatus();
  renderAllEmptyFallbacks();
  renderRoutingStats(null);
  renderHome();

  if (!isFirebaseConfigured()) {
    configBanner.classList.remove('hidden');
  } else {
    getFirebaseContext();
  }

  await Promise.all([refreshOnDeviceChip(), checkSpriteHealth()]);

  if ('serviceWorker' in navigator && import.meta.env.PROD) {
    navigator.serviceWorker.register('/sw.js').catch(() => {});
  }
}

boot();
