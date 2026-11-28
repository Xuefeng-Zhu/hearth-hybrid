import {
  getFirebaseContext,
  checkOnDeviceAvailability,
  isFirebaseConfigured,
} from './firebase.js';
import { runAssistant } from './assistant.js';
import { spriteApi } from './api.js';
import { createEmberMascot, setEmberPose, emberPoseLabel } from './ember.js';
import { mountIcons } from './icons.js';
import { renderMarkdown } from './markdown.js';

const PRIVATE_MEMORY_KEY = 'hearth_hybrid_private_memory_v1';

const VIEW_TITLES = {
  chat: 'Chat',
  memory: 'Memory',
  reminders: 'Reminders',
  timeline: 'Timeline',
  routing: 'Routing Log',
};

// --- Local state ---
let syncedMemory = [];
let privateMemory = loadPrivateMemory();
let spriteOnline = false;
let poseResetTimer = null;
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

function updateEmberState(pose, { detail = '', gaze = 0, revertAfterMs = 0 } = {}) {
  if (poseResetTimer) {
    clearTimeout(poseResetTimer);
    poseResetTimer = null;
  }
  setEmberPose(headerMascot, { pose, gaze });
  setEmberPose(welcomeMascot, { pose, gaze });
  if (avatarCaption) {
    avatarCaption.textContent = emberPoseLabel(pose, detail || 'Visible hybrid routing');
  }
  if (threadActivity) {
    const busy = pose === 'thinking' || pose === 'working';
    threadActivity.hidden = !busy;
    if (busy) threadActivity.textContent = pose === 'working' ? 'Working' : 'Thinking';
  }
  if (revertAfterMs > 0) {
    poseResetTimer = setTimeout(() => {
      updateEmberState('idle');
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

function appendUserMessage(text) {
  markChatActive();
  const article = document.createElement('article');
  article.className = 'msg msg--user';
  article.innerHTML = `
    <div class="msg__meta"><span class="msg__sender">You</span></div>
    <div class="msg__body">${escapeHtml(text)}</div>
  `;
  chatMessages.appendChild(article);
  scrollChatToBottom();
}

function appendEmberMessage(res) {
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

  const card = document.createElement('div');
  card.className = 'msg__card';
  card.innerHTML = `
    <div class="msg__meta">
      <span class="msg__sender">Ember</span>
      <span class="badge ${bClass}">${escapeHtml(res.badge)}</span>
      <button type="button" class="why-btn" aria-expanded="false">Why?</button>
    </div>
    <div class="msg__body">${renderMarkdown(res.text)}</div>
    <div class="why-details hidden">
      <p><strong>Rule:</strong> <code>${escapeHtml(res.routeDecision.rule_id)}</code> — ${escapeHtml(res.routeDecision.reason)}</p>
      <p><strong>Ran on:</strong> ${escapeHtml(res.ranOn)} · <strong>Latency:</strong> ${res.latencyMs} ms · <strong>Classifier:</strong> ${res.usedFallbackClassifier ? 'local regex fallback' : 'on-device AI'}</p>
      <p><strong>Signals:</strong> sensitive=${res.classifier.sensitive}, complexity=${res.classifier.complexity}, world_knowledge=${res.classifier.needs_world_knowledge}</p>
      ${redactedBlock}
    </div>
  `;

  const whyBtn = card.querySelector('.why-btn');
  const whyDetails = card.querySelector('.why-details');
  whyBtn.addEventListener('click', () => {
    const open = whyDetails.classList.toggle('hidden') === false;
    whyBtn.setAttribute('aria-expanded', String(open));
  });

  article.append(createEmberMascot('idle'), card);
  chatMessages.appendChild(article);
  scrollChatToBottom();
}

function appendErrorMessage(message) {
  markChatActive();
  const article = document.createElement('article');
  article.className = 'msg msg--error';

  const card = document.createElement('div');
  card.className = 'msg__card';
  card.innerHTML = `
    <div class="msg__meta"><span class="msg__sender">Ember</span></div>
    <div class="msg__body">${escapeHtml(message)}</div>
  `;

  article.append(createEmberMascot('concerned'), card);
  chatMessages.appendChild(article);
  scrollChatToBottom();
}

// --- Status indicators ---
function updateOnlineStatus() {
  const online = navigator.onLine;
  offlinePill.classList.toggle('status-pill--online', online);
  offlinePill.classList.toggle('status-pill--offline', !online);
  offlineLabel.textContent = online ? 'Online' : 'Offline — local only';
  updateRoutePreview();
}

function updateRoutePreview() {
  if (keepOnDeviceToggle.checked) {
    routePreview.textContent = 'Forcing on-device (ONLY_ON_DEVICE)';
  } else if (!navigator.onLine) {
    routePreview.textContent = 'Offline — will use on-device fallback';
  } else {
    routePreview.textContent = 'Smart routing active';
  }
}

async function refreshOnDeviceChip() {
  const probe = await checkOnDeviceAvailability();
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
}

async function checkSpriteHealth() {
  if (!navigator.onLine) {
    spriteOnline = false;
    spriteLabel.textContent = 'Sprite offline';
    return;
  }
  try {
    await spriteApi.healthz();
    spriteOnline = true;
    spritePill.classList.remove('status-pill--muted');
    spritePill.classList.add('status-pill--online');
    spriteLabel.textContent = 'Sprite connected';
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
  const combined = [
    ...privateMemory.map((n) => ({ ...n, private: true })),
    ...syncedMemory.map((n) => ({ ...n, private: false })),
  ];
  if (combined.length === 0) {
    renderEmptyState(memoryList, 'No household notes yet. Add a synced or private note above.');
    return;
  }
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
    return;
  }
  try {
    const reminders = await spriteApi.listReminders();
    if (reminders.length === 0) {
      renderEmptyState(remindersList, 'No reminders scheduled yet.');
      return;
    }
    remindersList.innerHTML = reminders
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
  } catch (err) {
    renderEmptyState(remindersList, err.message);
  }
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
  const cards = [
    { label: 'Total Requests', value: stats.total_requests ?? 0 },
    { label: 'On Device', value: (bySide.on_device ?? 0) + (bySide.offline_fallback ?? 0) },
    { label: 'Cloud', value: bySide.cloud ?? 0 },
    { label: 'Redacted → Cloud', value: bySide.redacted_cloud ?? 0 },
    { label: 'Tokens Kept Local', value: stats.tokens_kept_local ?? 0 },
    { label: 'Avg Latency (ms)', value: Math.round(stats.avg_latency_ms ?? 0) },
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

// --- Navigation & Mobile Drawer ---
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
  if (target === 'timeline') refreshTimeline();
  if (target === 'routing') refreshRoutingStats();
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

// --- Event Listeners ---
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
  if (!prompt) return;

  chatInput.value = '';
  resizeChatInput();
  sendBtn.disabled = true;
  appendUserMessage(prompt);
  updateEmberState('thinking', { detail: 'Routing request' });

  try {
    const res = await runAssistant(prompt, {
      keepOnDevice: keepOnDeviceToggle.checked,
      online: navigator.onLine,
      contextNotes: getAllContextNotes(),
      apiClient: spriteOnline ? spriteApi : null,
    });

    localStats.total_requests += 1;
    localStats.by_actual_side[res.actualSide] =
      (localStats.by_actual_side[res.actualSide] || 0) + 1;
    localStats.tokens_kept_local += res.tokensLocal;
    localStats.tokens_sent_cloud += res.tokensCloud;
    localStats.total_latency_ms += res.latencyMs;

    appendEmberMessage(res);
    updateEmberState('happy', { detail: res.badge, revertAfterMs: 1500 });
    refreshRoutingStats();
  } catch (err) {
    appendErrorMessage(err?.message || 'Unable to complete request.');
    updateEmberState('concerned', { detail: 'Check configuration', revertAfterMs: 1800 });
  } finally {
    sendBtn.disabled = false;
    chatInput.focus();
  }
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
    updateEmberState('remembering', { detail: 'Saved on device', revertAfterMs: 1500 });
  } else {
    try {
      await spriteApi.putMemory({ key, value, tags, private: false });
      await Promise.all([refreshMemory(), refreshTimeline()]);
      updateEmberState('remembering', { detail: 'Synced to Sprite', revertAfterMs: 1500 });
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
