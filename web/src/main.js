import {
  getFirebaseContext,
  checkOnDeviceAvailability,
  isFirebaseConfigured,
  syncCloudModelTools,
} from './firebase.js';
import { runAssistant } from './assistant.js';
import { spriteApi } from './api.js';
import { isSafeHttpUrl } from './tools.js';
import { createEmberMascot, setEmberPose } from './ember.js';
import { mountIcons, iconMarkup, createIcon } from './icons.js';
import { renderMarkdown } from './markdown.js';

const PRIVATE_MEMORY_KEY = 'hearth_hybrid_private_memory_v1';

const VIEW_TITLES = {
  home: 'Home',
  chat: 'Chat',
  timeline: 'Timeline',
  reminders: 'Reminders',
  memory: 'Memory',
  routing: 'Routing log',
};

// --- Local state ---
let syncedMemory = [];
let privateMemory = loadPrivateMemory();
let remindersData = [];
let latestRemoteRoutingStats = null;
let spriteOnline = false;
let toolsStatus = null;
let hasLoadedToolsOnce = false;
let isSending = false;
let poseResetTimer = null;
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
const sidebarModeLabel = document.getElementById('sidebar-mode-label');
const drawerModeLabel = document.getElementById('drawer-mode-label');
const openSettingsBtn = document.getElementById('open-settings-btn');
const drawerSettingsBtn = document.getElementById('drawer-settings-btn');
const settingsDialog = document.getElementById('settings-dialog');
const settingsRoutingMode = document.getElementById('settings-routing-mode');
const settingsNanoStatus = document.getElementById('settings-nano-status');
const settingsSpriteStatus = document.getElementById('settings-sprite-status');
const settingsNanoHint = document.getElementById('settings-nano-hint');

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
const memTags = document.getElementById('mem-tags');
const memValue = document.getElementById('mem-value');
const memPrivate = document.getElementById('mem-private');
const memoryList = document.getElementById('memory-list');

const reminderForm = document.getElementById('reminder-form');
const remTitle = document.getElementById('rem-title');
const remBody = document.getElementById('rem-body');
const remDue = document.getElementById('rem-due');
const remindersList = document.getElementById('reminders-list');

const timelineList = document.getElementById('timeline-list');
const refreshTimelineBtn = document.getElementById('refresh-timeline-btn');

const routingStatsEl = document.getElementById('routing-stats');
const refreshRoutingBtn = document.getElementById('refresh-routing-btn');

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

function renderHome() {
  if (!homeGrid) return;

  const now = new Date();
  if (homeDateFull) {
    homeDateFull.dateTime = now.toISOString().slice(0, 10);
    homeDateFull.textContent = formatTodayHeading(now);
  }

  const hour = now.getHours();
  const isQuietHours = hour >= 22 || hour < 7;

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

  if (remindersData.length === 0) {
    const emptyRem = document.createElement('p');
    emptyRem.className = 'home-meta';
    emptyRem.textContent = 'No upcoming reminders scheduled.';
    todayBody.append(emptyRem);
  } else {
    const ul = document.createElement('ul');
    ul.className = 'home-rows';
    remindersData.slice(0, 4).forEach((r) => {
      const li = document.createElement('li');
      li.className = 'home-row-clickable';
      li.innerHTML = `
        <time datetime="${escapeHtml(r.due_at || '')}">${escapeHtml(formatReminderDueShort(r.due_at))}</time>
        <span>${escapeHtml(r.title)}</span>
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
    onPrimaryClick: () => selectTab('routing'),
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

  homeGrid.replaceChildren(todayCard, memoryCard, routingCard, askEmberCard);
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
  const query = chatSearchInput ? chatSearchInput.value.trim().toLowerCase() : '';
  const allMsgs = Array.from(chatMessages.querySelectorAll('.msg:not(.msg--thinking)'));
  if (!query || chatFindBar?.classList.contains('hidden')) {
    allMsgs.forEach((el) => el.classList.remove('hidden'));
    if (chatSearchCount) chatSearchCount.textContent = '';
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

function buildMessageToolbar({ copyText, retryPrompt, createdAt }) {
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

  const card = document.createElement('div');
  card.className = 'msg__card';
  card.innerHTML = `<div class="msg__body">${renderMarkdown(res.text)}</div>`;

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
  });

  content.append(card, routeRow, whyDetails, toolbar);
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

async function submitChatPrompt(rawPrompt) {
  const prompt = String(rawPrompt ?? '').trim();
  if (!prompt || isSending) return;

  isSending = true;
  sendBtn.disabled = true;
  syncRetryButtonsDisabled();

  appendUserMessage(prompt);
  updateEmberState('thinking');
  const thinkingEl = appendThinkingMessage();

  try {
    const res = await runAssistant(prompt, {
      keepOnDevice: keepOnDeviceToggle.checked,
      online: navigator.onLine,
      contextNotes: getAllContextNotes(),
      apiClient: spriteOnline ? spriteApi : null,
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

// --- Status indicators ---
function updateSidebarMode() {
  const modeText = !navigator.onLine
    ? 'Offline mode'
    : keepOnDeviceToggle?.checked
      ? 'On-device only'
      : 'Hybrid mode';
  if (sidebarModeLabel) sidebarModeLabel.textContent = modeText;
  if (drawerModeLabel) drawerModeLabel.textContent = modeText;
  if (settingsRoutingMode) settingsRoutingMode.textContent = modeText;
}

function updateOnlineStatus() {
  const online = navigator.onLine;
  offlinePill.classList.toggle('status-pill--online', online);
  offlinePill.classList.toggle('status-pill--offline', !online);
  offlineLabel.textContent = online ? 'Online' : 'Offline — local only';
  updateRoutePreview();
  updateSidebarMode();
}

function updateRoutePreview() {
  if (keepOnDeviceToggle.checked) {
    routePreview.textContent = 'Forcing on-device (ONLY_ON_DEVICE)';
    chatInput.placeholder = 'Message Hearth (on device)…';
  } else if (!navigator.onLine) {
    routePreview.textContent = 'Offline — will use on-device fallback';
    chatInput.placeholder = 'Message Hearth…';
  } else {
    routePreview.textContent = 'Smart routing active';
    chatInput.placeholder = 'Message Hearth…';
  }
  updateSidebarMode();
}

function syncSettingsModal() {
  const nanoDisplay = getOnDeviceDisplay();
  if (settingsNanoStatus) settingsNanoStatus.textContent = nanoDisplay.label;
  if (settingsSpriteStatus) {
    settingsSpriteStatus.textContent = spriteOnline ? 'Connected' : 'Offline / Local';
  }
  if (settingsNanoHint) settingsNanoHint.textContent = onDeviceState.hint;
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
  syncSettingsModal();
  renderHome();
}

async function checkSpriteHealth() {
  if (!navigator.onLine) {
    spriteOnline = false;
    spriteLabel.textContent = 'Sprite offline';
    syncSettingsModal();
    renderHome();
    return;
  }
  try {
    await spriteApi.healthz();
    spriteOnline = true;
    spritePill.classList.remove('status-pill--muted');
    spritePill.classList.add('status-pill--online');
    spriteLabel.textContent = 'Sprite connected';
    syncSettingsModal();
    await Promise.all([
      refreshMemory(),
      refreshReminders(),
      refreshTimeline(),
      refreshRoutingStats(),
    ]);
  } catch {
    spriteOnline = false;
    spritePill.classList.remove('status-pill--online');
    spritePill.classList.add('status-pill--muted');
    spriteLabel.textContent = 'Sprite unreachable';
    syncSettingsModal();
    renderMemoryList();
    renderRoutingStats(null);
  }
}

// --- Side Panel / Workspace View Renderers ---
function renderEmptyState(container, message, withMascot = false) {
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

function renderMemoryList() {
  const combined = getAllContextNotes();
  if (combined.length === 0) {
    renderEmptyState(memoryList, 'No household notes yet. Add a synced or private note above.');
  } else {
    memoryList.innerHTML = combined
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

async function refreshReminders() {
  if (!spriteOnline) {
    renderEmptyState(remindersList, 'Connect Sprite backend to view & schedule reminders.');
    renderHome();
    return;
  }
  try {
    const reminders = await spriteApi.listReminders();
    remindersData = Array.isArray(reminders) ? reminders : [];
    if (remindersData.length === 0) {
      renderEmptyState(remindersList, 'No reminders scheduled yet.');
    } else {
      remindersList.innerHTML = remindersData
        .map(
          (r) => `
          <div class="item-card">
            <div class="item-card__top">
              <span class="item-card__title">${escapeHtml(r.title)}</span>
              <span class="badge badge--on-device">${escapeHtml(r.status)}</span>
            </div>
            ${r.body ? `<div class="item-card__body">${escapeHtml(r.body)}</div>` : ''}
            <div class="item-card__meta">Due: ${escapeHtml(new Date(r.due_at).toLocaleString())}</div>
          </div>`
        )
        .join('');
    }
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
          await Promise.all([refreshMemory(), refreshReminders(), refreshTimeline()]);
        } catch (err) {
          alert(`Undo failed: ${err.message}`);
          btn.disabled = false;
        }
      });
    });
  } catch (err) {
    renderEmptyState(timelineList, err.message);
  }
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

  routingStatsEl.innerHTML = cards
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

// --- Navigation, Mobile Drawer & Dialogs ---
function selectTab(target) {
  document.querySelectorAll('.tab').forEach((b) => {
    const active = b.dataset.tab === target;
    b.classList.toggle('tab--active', active);
    b.setAttribute('aria-selected', String(active));
    if (active) {
      b.setAttribute('aria-current', 'page');
    } else {
      b.removeAttribute('aria-current');
    }
  });
  document.querySelectorAll('.tab-pane').forEach((pane) => {
    pane.classList.toggle('tab-pane--active', pane.id === `tab-${target}`);
  });
  if (viewTitle) {
    viewTitle.textContent = VIEW_TITLES[target] || 'Hearth';
  }
  if (workspaceDrawer?.open) {
    workspaceDrawer.close();
  }
  if (target === 'home') renderHome();
  if (target === 'timeline') refreshTimeline();
  if (target === 'routing') refreshRoutingStats();
}

function openSettingsModal() {
  if (workspaceDrawer?.open) {
    workspaceDrawer.close();
  }
  syncSettingsModal();
  if (settingsDialog && typeof settingsDialog.showModal === 'function') {
    settingsDialog.showModal();
  }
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

if (settingsDialog) {
  settingsDialog.addEventListener('click', (e) => {
    if (e.target === settingsDialog) {
      settingsDialog.close();
    }
  });
}

openSettingsBtn?.addEventListener('click', openSettingsModal);
drawerSettingsBtn?.addEventListener('click', openSettingsModal);

document.addEventListener('click', () => {
  closeAllHomeMenus();
});

document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape') {
    closeAllHomeMenus();
    if (chatFindBar && !chatFindBar.classList.contains('hidden')) {
      toggleChatSearch(false);
    }
  }
});

// --- Chat Search ---
function toggleChatSearch(forceOpen) {
  if (!chatFindBar || !openChatSearchBtn) return;
  const open =
    typeof forceOpen === 'boolean' ? forceOpen : chatFindBar.classList.contains('hidden');
  chatFindBar.classList.toggle('hidden', !open);
  openChatSearchBtn.setAttribute('aria-expanded', String(open));
  if (open) {
    chatSearchInput?.focus();
    applyChatSearchFilter();
  } else {
    if (chatSearchInput) chatSearchInput.value = '';
    applyChatSearchFilter();
  }
}

openChatSearchBtn?.addEventListener('click', () => toggleChatSearch());
closeChatSearchBtn?.addEventListener('click', () => toggleChatSearch(false));
chatSearchInput?.addEventListener('input', applyChatSearchFilter);

// --- Event Listeners ---
homeRefreshBtn?.addEventListener('click', () => {
  refreshOnDeviceChip();
  if (spriteOnline) {
    Promise.all([refreshMemory(), refreshReminders(), refreshRoutingStats()]);
  } else {
    checkSpriteHealth();
  }
});

onDeviceChip.addEventListener('click', () => {
  const willShow = onDeviceHint.classList.contains('hidden');
  onDeviceHint.classList.toggle('hidden', !willShow);
  onDeviceChip.setAttribute('aria-expanded', String(willShow));
});

dismissHintBtn.addEventListener('click', () => {
  onDeviceHint.classList.add('hidden');
  onDeviceChip.setAttribute('aria-expanded', 'false');
});

keepOnDeviceToggle.addEventListener('change', updateRoutePreview);

document.querySelectorAll('.sample-chip').forEach((chip) => {
  chip.addEventListener('click', () => {
    chatInput.value = chip.dataset.prompt || '';
    resizeChatInput();
    chatInput.focus();
    updateEmberState('listening', { gaze: 0.2, revertAfterMs: 1650 });
  });
});

document.querySelectorAll('.tab').forEach((tabBtn) => {
  tabBtn.addEventListener('click', () => {
    selectTab(tabBtn.dataset.tab);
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
  const tags = memTags.value
    .split(',')
    .map((t) => t.trim())
    .filter(Boolean);
  const isPrivate = memPrivate.checked;
  if (!key || !value) return;

  if (isPrivate) {
    const updated = privateMemory.filter((n) => n.key !== key);
    updated.unshift({ key, value, tags, updated_at: new Date().toISOString() });
    savePrivateMemory(updated);
    renderMemoryList();
    updateEmberState('remembering', { revertAfterMs: 1500 });
  } else {
    try {
      await spriteApi.putMemory({ key, value, tags, private: false });
      await Promise.all([refreshMemory(), refreshTimeline()]);
      updateEmberState('remembering', { revertAfterMs: 1500 });
    } catch (err) {
      alert(`Could not sync note to Sprite: ${err.message}`);
      return;
    }
  }

  memKey.value = '';
  memValue.value = '';
  memTags.value = '';
  memPrivate.checked = false;
});

reminderForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  const title = remTitle.value.trim();
  const body = remBody.value.trim();
  const dueLocal = remDue.value;
  if (!title || !dueLocal) return;

  try {
    const dueIso = new Date(dueLocal).toISOString();
    await spriteApi.createReminder({ title, body, due_at: dueIso });
    remTitle.value = '';
    remBody.value = '';
    await Promise.all([refreshReminders(), refreshTimeline()]);
  } catch (err) {
    alert(`Could not schedule reminder: ${err.message}`);
  }
});

refreshTimelineBtn.addEventListener('click', refreshTimeline);
refreshRoutingBtn.addEventListener('click', refreshRoutingStats);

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

async function boot() {
  mountIcons();
  initEmberMascots();
  initDefaultDueTime();
  updateOnlineStatus();
  renderMemoryList();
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
