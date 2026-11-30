/**
 * Chat threads (sidebar + mobile drawer, lazy thread persistence, ⋯ menu with
 * Rename / Pin / Summary / Delete + Undo) and Chat search grouped by thread.
 *
 * Summaries are generated strictly on the client using getFirebaseContext().models.hybrid
 * and written to the Sprite as plain text via PUT /v1/threads/{id}.
 */

import { createIcon, iconMarkup } from './icons.js';
import { redact, reinsert } from './redact.js';
import { formatRelativeTime } from './hearth-helpers.js';

export const VIRTUAL_MAIN_ID = 'main';

/**
 * Organize raw Sprite threads into `{ main, sideChats, all }`:
 * - `main`: existing thread titled "Main" (case-insensitive) or a virtual Main entry.
 * - `sideChats`: remaining non-deleted threads sorted with pinned first, then updated_at desc.
 *
 * @param {Array<Record<string, any>>} [rawThreads]
 * @returns {{
 *   main: Record<string, any>,
 *   sideChats: Array<Record<string, any>>,
 *   all: Array<Record<string, any>>,
 * }}
 */
export function organizeThreads(rawThreads = []) {
  const list = Array.isArray(rawThreads) ? rawThreads.filter((t) => t && typeof t === 'object') : [];

  let mainThread = null;
  const others = [];

  for (const t of list) {
    const isMainTitle = String(t.title ?? '').trim().toLowerCase() === 'main';
    if (!mainThread && (t.id === VIRTUAL_MAIN_ID || isMainTitle)) {
      mainThread = {
        ...t,
        title: 'Main',
        isMain: true,
        virtual: Boolean(t.virtual),
      };
    } else {
      others.push({
        ...t,
        title: String(t.title || 'New chat'),
        pinned: Boolean(t.pinned),
        isMain: false,
        virtual: Boolean(t.virtual),
      });
    }
  }

  if (!mainThread) {
    mainThread = {
      id: VIRTUAL_MAIN_ID,
      title: 'Main',
      summary: '',
      pinned: true,
      message_count: 0,
      isMain: true,
      virtual: true,
    };
  }

  others.sort((a, b) => {
    if (Boolean(a.pinned) !== Boolean(b.pinned)) {
      return a.pinned ? -1 : 1;
    }
    const ta = a.updated_at ? Date.parse(a.updated_at) : 0;
    const tb = b.updated_at ? Date.parse(b.updated_at) : 0;
    return (Number.isFinite(tb) ? tb : 0) - (Number.isFinite(ta) ? ta : 0);
  });

  return {
    main: mainThread,
    sideChats: others,
    all: [mainThread, ...others],
  };
}

/**
 * Group `/v1/threads/search` results by thread while preserving relevance/recency order.
 *
 * @param {Array<Record<string, any>>} [results]
 * @returns {Array<{ thread_id: string, thread_title: string, results: Array<Record<string, any>> }>}
 */
export function groupThreadSearchResults(results = []) {
  const groups = new Map();
  if (!Array.isArray(results)) return [];
  for (const row of results) {
    if (!row || typeof row !== 'object' || !row.thread_id) continue;
    const tid = String(row.thread_id);
    if (!groups.has(tid)) {
      groups.set(tid, {
        thread_id: tid,
        thread_title: String(row.thread_title || 'Chat'),
        results: [],
      });
    }
    groups.get(tid).results.push(row);
  }
  return [...groups.values()];
}

/**
 * Normalize model summary output to at most two clean sentences.
 *
 * @param {unknown} raw
 * @returns {string}
 */
export function normalizeTwoSentenceSummary(raw) {
  const cleaned = String(raw ?? '')
    .replace(/^\s*[-*#>]+\s+/gm, '')
    .replace(/\s+/g, ' ')
    .trim();
  if (!cleaned) return '';
  const sentences = cleaned.match(/[^.!?]+[.!?]+|[^.!?]+$/g) || [cleaned];
  return sentences
    .slice(0, 2)
    .map((s) => s.trim())
    .filter(Boolean)
    .join(' ')
    .slice(0, 600);
}

/**
 * Create the Chat Threads & Chat Search controller.
 *
 * @param {{
 *   spriteApi: any,
 *   isSpriteOnline: () => boolean,
 *   getFirebaseContext: () => any,
 *   sidebarContainer: HTMLElement | null,
 *   drawerContainer: HTMLElement | null,
 *   threadTitleEl: HTMLElement | null,
 *   chatViewEl: HTMLElement | null,
 *   chatMessagesEl: HTMLElement | null,
 *   openChatSearchBtn: HTMLElement | null,
 *   chatFindBar: HTMLElement | null,
 *   chatSearchInput: HTMLInputElement | null,
 *   chatSearchCount: HTMLElement | null,
 *   closeChatSearchBtn: HTMLElement | null,
 *   selectChatTab: () => void,
 *   prefillComposer: (text: string) => void,
 *   renderStoredMessages: (messages: Array<any>) => void,
 *   clearChatTranscript: () => void,
 *   showToast: (opts: any) => void,
 *   refreshTimeline: () => Promise<void>,
 * }} deps
 */
export function createThreadsController(deps) {
  const {
    spriteApi,
    isSpriteOnline,
    getFirebaseContext,
    sidebarContainer,
    drawerContainer,
    threadTitleEl,
    openChatSearchBtn,
    chatFindBar,
    chatSearchInput,
    chatSearchCount,
    closeChatSearchBtn,
    selectChatTab,
    prefillComposer,
    renderStoredMessages,
    clearChatTranscript,
    showToast,
    refreshTimeline,
  } = deps;

  let rawThreads = [];
  let unavailable = false;
  let loadedOnce = false;
  let currentThread = {
    id: VIRTUAL_MAIN_ID,
    title: 'Main',
    summary: '',
    pinned: true,
    isMain: true,
    virtual: true,
  };
  let renamingThreadId = null;

  // Floating menu & summary popover mounted on document.body
  const menuPopover = document.createElement('div');
  menuPopover.className = 'thread-menu-popover card hidden';
  menuPopover.setAttribute('role', 'menu');
  document.body.append(menuPopover);

  const summaryPopover = document.createElement('div');
  summaryPopover.className = 'thread-summary-popover card hidden';
  summaryPopover.setAttribute('role', 'dialog');
  summaryPopover.setAttribute('aria-label', 'Chat summary');
  document.body.append(summaryPopover);

  // Search results container inside #chat-find
  const searchResultsEl = document.createElement('div');
  searchResultsEl.id = 'chat-search-results';
  searchResultsEl.className = 'chat-search-results hidden';
  searchResultsEl.setAttribute('role', 'listbox');
  if (chatFindBar) {
    chatFindBar.append(searchResultsEl);
  }

  let activeMenuTrigger = null;
  let searchDebounceTimer = null;
  let searchSeq = 0;

  function closeMenu() {
    menuPopover.classList.add('hidden');
    menuPopover.replaceChildren();
    if (activeMenuTrigger) {
      activeMenuTrigger.setAttribute('aria-expanded', 'false');
      activeMenuTrigger = null;
    }
  }

  function closeSummaryPopover() {
    summaryPopover.classList.add('hidden');
    summaryPopover.replaceChildren();
  }

  function positionFloating(el, anchorRect, widthGuess = 200) {
    const vw = window.innerWidth || 1024;
    const vh = window.innerHeight || 768;
    const left = Math.max(8, Math.min(anchorRect.left, vw - widthGuess - 12));
    const below = anchorRect.bottom + 6;
    const top = below + 180 > vh ? Math.max(8, anchorRect.top - 180) : below;
    el.style.left = `${Math.round(left)}px`;
    el.style.top = `${Math.round(top)}px`;
  }

  function syncHeaderTitle() {
    if (threadTitleEl) {
      threadTitleEl.textContent = currentThread?.title || 'Main';
    }
    if (chatSearchInput && chatSearchInput.placeholder.startsWith('Find in')) {
      chatSearchInput.placeholder = 'Search chats…';
      chatSearchInput.setAttribute('aria-label', 'Search chats');
    }
  }

  function getOrganized() {
    const org = organizeThreads(rawThreads);
    // Keep currentThread synced with latest server metadata if matching
    if (!currentThread.virtual) {
      const match = org.all.find((t) => t.id === currentThread.id);
      if (match) {
        currentThread = match;
      }
    } else if (currentThread.isMain && !org.main.virtual) {
      currentThread = org.main;
    }
    syncHeaderTitle();
    return org;
  }

  function renderHost(container, org) {
    if (!container) return;
    if (unavailable || (!isSpriteOnline() && !loadedOnce)) {
      container.classList.add('hidden');
      container.replaceChildren();
      return;
    }
    container.classList.remove('hidden');
    container.replaceChildren();

    const header = document.createElement('div');
    header.className = 'threads-section__header';

    const label = document.createElement('span');
    label.className = 'threads-section__label';
    label.textContent = 'Chats';

    const newBtn = document.createElement('button');
    newBtn.type = 'button';
    newBtn.className = 'threads-new-btn';
    newBtn.innerHTML = `${iconMarkup('plus', 14)}<span>New chat</span>`;
    newBtn.addEventListener('click', () => {
      startNewChat();
    });

    header.append(label, newBtn);

    const list = document.createElement('div');
    list.className = 'threads-list';

    const entries = [...org.all];
    if (
      currentThread.virtual &&
      !currentThread.isMain &&
      !entries.some((t) => t.id === currentThread.id)
    ) {
      entries.splice(1, 0, currentThread);
    }

    for (const thread of entries) {
      const isActive =
        thread.id === currentThread.id || (thread.isMain && currentThread.isMain);

      if (renamingThreadId && renamingThreadId === thread.id && !thread.virtual) {
        const form = document.createElement('form');
        form.className = 'thread-rename-form';
        const input = document.createElement('input');
        input.type = 'text';
        input.className = 'thread-rename-input';
        input.value = thread.title;
        input.maxLength = 120;
        input.required = true;

        const saveBtn = document.createElement('button');
        saveBtn.type = 'submit';
        saveBtn.className = 'icon-button';
        saveBtn.title = 'Save title';
        saveBtn.setAttribute('aria-label', 'Save title');
        saveBtn.append(createIcon('check', 15));

        const cancelBtn = document.createElement('button');
        cancelBtn.type = 'button';
        cancelBtn.className = 'icon-button';
        cancelBtn.title = 'Cancel';
        cancelBtn.setAttribute('aria-label', 'Cancel');
        cancelBtn.append(createIcon('x', 15));
        cancelBtn.addEventListener('click', () => {
          renamingThreadId = null;
          renderAll();
        });

        form.addEventListener('submit', async (e) => {
          e.preventDefault();
          const nextTitle = input.value.trim();
          renamingThreadId = null;
          if (!nextTitle || nextTitle === thread.title) {
            renderAll();
            return;
          }
          try {
            const res = await spriteApi.updateThread(thread.id, { title: nextTitle });
            if (res?.thread && currentThread.id === thread.id) {
              currentThread = { ...currentThread, ...res.thread };
            }
            await refreshThreads();
          } catch {
            renderAll();
          }
        });

        form.append(input, saveBtn, cancelBtn);
        list.append(form);
        queueMicrotask(() => {
          input.focus();
          input.select();
        });
        continue;
      }

      const row = document.createElement('div');
      row.className = `thread-row${isActive ? ' thread-row--active' : ''}`;

      const selectBtn = document.createElement('button');
      selectBtn.type = 'button';
      selectBtn.className = 'thread-link';
      selectBtn.dataset.threadId = thread.id;
      if (isActive) selectBtn.setAttribute('aria-current', 'true');

      if (thread.pinned && !thread.isMain) {
        const pinSpan = document.createElement('span');
        pinSpan.className = 'thread-pin-icon';
        pinSpan.innerHTML = iconMarkup('pin', 13);
        selectBtn.append(pinSpan);
      }

      const titleSpan = document.createElement('span');
      titleSpan.className = 'thread-label';
      titleSpan.textContent = thread.title;
      selectBtn.append(titleSpan);

      selectBtn.addEventListener('click', () => {
        selectThread(thread);
      });

      const moreBtn = document.createElement('button');
      moreBtn.type = 'button';
      moreBtn.className = 'thread-overflow icon-button';
      moreBtn.title = `Actions for ${thread.title}`;
      moreBtn.setAttribute('aria-label', `Actions for ${thread.title}`);
      moreBtn.setAttribute('aria-haspopup', 'menu');
      moreBtn.setAttribute('aria-expanded', 'false');
      moreBtn.append(createIcon('more', 16));
      moreBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        openThreadMenu(thread, moreBtn);
      });

      row.append(selectBtn, moreBtn);
      list.append(row);
    }

    container.append(header, list);
  }

  function renderAll() {
    const org = getOrganized();
    renderHost(sidebarContainer, org);
    renderHost(drawerContainer, org);
  }

  function openThreadMenu(thread, triggerBtn) {
    if (activeMenuTrigger === triggerBtn && !menuPopover.classList.contains('hidden')) {
      closeMenu();
      return;
    }
    closeMenu();
    closeSummaryPopover();
    activeMenuTrigger = triggerBtn;
    triggerBtn.setAttribute('aria-expanded', 'true');

    const anchorRect = triggerBtn.getBoundingClientRect();

    const addItem = (label, iconName, disabled, fn) => {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'thread-menu__item';
      btn.setAttribute('role', 'menuitem');
      btn.disabled = Boolean(disabled);
      btn.innerHTML = `${iconMarkup(iconName, 15)}<span>${label}</span>`;
      btn.addEventListener('click', (e) => {
        e.stopPropagation();
        closeMenu();
        fn();
      });
      menuPopover.append(btn);
    };

    addItem('Summary', 'book', false, () => {
      openSummaryForThread(thread, anchorRect);
    });

    addItem('Rename', 'edit', thread.virtual || thread.isMain, () => {
      renamingThreadId = thread.id;
      renderAll();
    });

    addItem(
      thread.pinned ? 'Unpin' : 'Pin',
      'pin',
      thread.virtual || thread.isMain,
      async () => {
        try {
          await spriteApi.updateThread(thread.id, { pinned: !thread.pinned });
          await refreshThreads();
        } catch {
          // degrade gracefully
        }
      }
    );

    addItem('Delete', 'trash', thread.virtual, async () => {
      try {
        const res = await spriteApi.deleteThread(thread.id);
        if (currentThread.id === thread.id) {
          currentThread = {
            id: VIRTUAL_MAIN_ID,
            title: 'Main',
            summary: '',
            pinned: true,
            isMain: true,
            virtual: true,
          };
          clearChatTranscript();
          syncHeaderTitle();
        }
        await Promise.all([refreshThreads(), refreshTimeline()]);
        showToast({
          message: `Deleted "${thread.title}"`,
          checkpointId: res?.checkpoint_id || null,
          onUndone: () => refreshThreads(),
        });
      } catch {
        // degrade gracefully
      }
    });

    menuPopover.classList.remove('hidden');
    positionFloating(menuPopover, anchorRect, 180);
  }

  async function generateSummaryText(thread) {
    let msgs = [];
    if (!thread.virtual && isSpriteOnline()) {
      try {
        const data = await spriteApi.listThreadMessages(thread.id, { limit: 60 });
        msgs = Array.isArray(data?.messages) ? data.messages : [];
      } catch {
        msgs = [];
      }
    }
    if (msgs.length === 0) {
      return 'No messages in this chat yet.';
    }

    const rawTranscript = msgs
      .slice(-24)
      .map((m) => `${m.role === 'user' ? 'User' : 'Ember'}: ${String(m.content ?? '')}`)
      .join('\n');

    const { redacted, mapping } = redact(rawTranscript);
    const ctx = getFirebaseContext?.();
    const model = ctx?.models?.hybrid || ctx?.models?.cloud || null;
    if (!model || typeof model.generateContent !== 'function') {
      return 'Configure Firebase AI to generate thread summaries.';
    }

    const prompt =
      'Summarize the following household chat conversation in exactly 2 concise sentences. ' +
      'Keep any [CATEGORY_N] placeholders unchanged:\n\n' +
      redacted;

    const result = await model.generateContent(prompt);
    const rawReply = result?.response?.text?.() ?? '';
    const restored = reinsert(rawReply, mapping);
    const summary = normalizeTwoSentenceSummary(restored) || restored.trim();

    if (summary && !thread.virtual && isSpriteOnline()) {
      try {
        await spriteApi.updateThread(thread.id, { summary });
        await refreshThreads();
      } catch {
        // ignore if Sprite unavailable
      }
    }
    return summary || 'Could not summarize this conversation.';
  }

  async function openSummaryForThread(thread, anchorRect) {
    closeSummaryPopover();
    summaryPopover.replaceChildren();

    const head = document.createElement('div');
    head.className = 'thread-summary__header split-heading';
    const h3 = document.createElement('h3');
    h3.textContent = `${thread.title} · Summary`;
    const closeBtn = document.createElement('button');
    closeBtn.type = 'button';
    closeBtn.className = 'icon-button';
    closeBtn.setAttribute('aria-label', 'Close summary');
    closeBtn.append(createIcon('x', 16));
    closeBtn.addEventListener('click', closeSummaryPopover);
    head.append(h3, closeBtn);

    const body = document.createElement('p');
    body.className = 'thread-summary__body';
    body.textContent = thread.summary || 'Generating 2-sentence summary…';

    const actions = document.createElement('div');
    actions.className = 'thread-summary__actions';
    const regenBtn = document.createElement('button');
    regenBtn.type = 'button';
    regenBtn.className = 'btn-secondary btn-sm';
    regenBtn.innerHTML = `${iconMarkup('refresh', 14)}<span>Regenerate</span>`;

    async function runSummarize() {
      regenBtn.disabled = true;
      body.textContent = 'Generating 2-sentence summary…';
      try {
        const summary = await generateSummaryText(thread);
        thread.summary = summary;
        body.textContent = summary;
      } catch (err) {
        body.textContent = err?.message || 'Unable to generate summary right now.';
      } finally {
        regenBtn.disabled = false;
      }
    }

    regenBtn.addEventListener('click', runSummarize);
    actions.append(regenBtn);

    summaryPopover.append(head, body, actions);
    summaryPopover.classList.remove('hidden');
    positionFloating(summaryPopover, anchorRect, 310);

    if (!thread.summary) {
      await runSummarize();
    }
  }

  async function refreshThreads() {
    if (!isSpriteOnline()) {
      renderAll();
      return;
    }
    try {
      const list = await spriteApi.listThreads();
      rawThreads = Array.isArray(list) ? list : [];
      unavailable = false;
      loadedOnce = true;
    } catch {
      unavailable = true;
    }
    renderAll();
  }

  async function selectThread(threadOrId) {
    closeMenu();
    closeSummaryPopover();
    const org = getOrganized();
    const target =
      typeof threadOrId === 'string'
        ? org.all.find((t) => t.id === threadOrId) || {
            id: threadOrId,
            title: 'Chat',
            summary: '',
            pinned: false,
            isMain: false,
            virtual: false,
          }
        : threadOrId;

    currentThread = target;
    syncHeaderTitle();
    renderAll();
    selectChatTab();

    if (target.virtual || !isSpriteOnline()) {
      clearChatTranscript();
      return;
    }

    try {
      const data = await spriteApi.listThreadMessages(target.id);
      if (data?.thread) {
        currentThread = {
          ...currentThread,
          ...data.thread,
          isMain: String(data.thread.title ?? '').trim().toLowerCase() === 'main',
          virtual: false,
        };
        syncHeaderTitle();
      }
      const messages = Array.isArray(data?.messages) ? data.messages : [];
      clearChatTranscript();
      if (messages.length > 0) {
        renderStoredMessages(messages);
      }
    } catch {
      // Degrade gracefully on 404/401/network error
      clearChatTranscript();
    }
  }

  async function startNewChat(initialTitle = 'New chat') {
    closeMenu();
    closeSummaryPopover();
    if (isSpriteOnline() && !unavailable) {
      try {
        const res = await spriteApi.createThread({ title: initialTitle });
        if (res?.thread) {
          await refreshThreads();
          await selectThread({
            ...res.thread,
            isMain: false,
            virtual: false,
          });
          return res.thread;
        }
      } catch {
        // Fall through to lazy virtual thread
      }
    }
    const lazyThread = {
      id: `virtual_${Date.now()}`,
      title: initialTitle,
      summary: '',
      pinned: false,
      isMain: false,
      virtual: true,
    };
    currentThread = lazyThread;
    syncHeaderTitle();
    clearChatTranscript();
    renderAll();
    selectChatTab();
    return lazyThread;
  }

  async function startSkillThread({ title, prompt }) {
    const threadTitle = String(title || 'Skill').trim() || 'Skill';
    await startNewChat(threadTitle);
    prefillComposer(String(prompt ?? ''));
  }

  async function recordTurn({ userText, assistantRes }) {
    // Store only public turns whose cloud execution Firebase actually reported.
    const route = assistantRes?.routeDecision?.route;
    if (
      assistantRes?.cloudExecutionConfirmed !== true ||
      assistantRes.actualSide !== 'cloud' ||
      assistantRes.classifier?.sensitive !== false ||
      (route !== 'cloud' && route !== 'hybrid')
    ) {
      return;
    }
    if (!isSpriteOnline() || unavailable) return;
    try {
      let threadId = currentThread.virtual ? null : currentThread.id;
      if (!threadId) {
        const desiredTitle = currentThread.isMain
          ? 'Main'
          : currentThread.title || 'New chat';
        const created = await spriteApi.createThread({ title: desiredTitle });
        if (created?.thread?.id) {
          threadId = created.thread.id;
          currentThread = {
            ...created.thread,
            isMain: desiredTitle.toLowerCase() === 'main',
            virtual: false,
          };
        }
      }
      if (!threadId) return;

      await spriteApi.addThreadMessage(threadId, {
        role: 'user',
        content: userText,
      });
      await spriteApi.addThreadMessage(threadId, {
        role: 'assistant',
        content: assistantRes.text,
        meta: {
          badge: assistantRes.badge || '',
          route: assistantRes.routeDecision?.route || '',
          actualSide: assistantRes.actualSide || '',
        },
      });
      await refreshThreads();
    } catch {
      // Degrade gracefully on 404/401/network error
    }
  }

  // --- Chat Search (calls searchThreads, groups by thread, click opens thread) ---
  function filterLocalMessagesFallback(query) {
    const msgsContainer = deps.chatMessagesEl;
    if (!msgsContainer) return;
    const allMsgs = Array.from(msgsContainer.querySelectorAll('.msg:not(.msg--thinking)'));
    if (!query || chatFindBar?.classList.contains('hidden')) {
      allMsgs.forEach((el) => el.classList.remove('hidden'));
      if (chatSearchCount) chatSearchCount.textContent = '';
      return;
    }
    const q = query.toLowerCase();
    let matches = 0;
    allMsgs.forEach((el) => {
      const text = el.querySelector('.msg__body')?.textContent?.toLowerCase() || '';
      const hit = text.includes(q);
      el.classList.toggle('hidden', !hit);
      if (hit) matches += 1;
    });
    if (chatSearchCount) {
      chatSearchCount.textContent = matches === 1 ? '1 match' : `${matches} matches`;
    }
  }

  function renderGroupedSearchResults(groups) {
    searchResultsEl.replaceChildren();
    if (groups.length === 0) {
      searchResultsEl.classList.add('hidden');
      return;
    }
    searchResultsEl.classList.remove('hidden');

    for (const group of groups) {
      const groupWrap = document.createElement('div');
      groupWrap.className = 'chat-search-group';

      const heading = document.createElement('div');
      heading.className = 'chat-search-group__title';
      heading.textContent = group.thread_title;
      groupWrap.append(heading);

      for (const hit of group.results) {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'chat-search-hit';
        btn.setAttribute('role', 'option');

        const snippet = document.createElement('span');
        snippet.className = 'chat-search-hit__snippet';
        snippet.textContent = String(hit.snippet ?? '');

        const meta = document.createElement('span');
        meta.className = 'chat-search-hit__meta';
        const speaker = hit.role === 'user' ? 'You' : 'Ember';
        const rel = formatRelativeTime(hit.created_at);
        meta.textContent = rel ? `${speaker} · ${rel}` : speaker;

        btn.append(snippet, meta);
        btn.addEventListener('click', async () => {
          toggleSearch(false);
          await selectThread(group.thread_id);
        });

        groupWrap.append(btn);
      }

      searchResultsEl.append(groupWrap);
    }
  }

  function runChatSearch() {
    const query = chatSearchInput ? chatSearchInput.value.trim() : '';
    clearTimeout(searchDebounceTimer);

    if (!query || chatFindBar?.classList.contains('hidden')) {
      searchResultsEl.classList.add('hidden');
      searchResultsEl.replaceChildren();
      filterLocalMessagesFallback('');
      return;
    }

    if (!isSpriteOnline() || unavailable) {
      searchResultsEl.classList.add('hidden');
      filterLocalMessagesFallback(query);
      return;
    }

    const seq = ++searchSeq;
    if (chatSearchCount) chatSearchCount.textContent = 'Searching…';

    searchDebounceTimer = setTimeout(async () => {
      try {
        const results = await spriteApi.searchThreads(query);
        if (seq !== searchSeq) return;
        const list = Array.isArray(results) ? results : [];
        const groups = groupThreadSearchResults(list);
        if (chatSearchCount) {
          chatSearchCount.textContent =
            list.length === 0
              ? 'No matches'
              : list.length === 1
                ? '1 result'
                : `${list.length} results`;
        }
        renderGroupedSearchResults(groups);
      } catch {
        if (seq !== searchSeq) return;
        searchResultsEl.classList.add('hidden');
        filterLocalMessagesFallback(query);
      }
    }, 160);
  }

  function toggleSearch(forceOpen) {
    if (!chatFindBar || !openChatSearchBtn) return;
    const open =
      typeof forceOpen === 'boolean' ? forceOpen : chatFindBar.classList.contains('hidden');
    chatFindBar.classList.toggle('hidden', !open);
    openChatSearchBtn.setAttribute('aria-expanded', String(open));
    if (open) {
      if (chatSearchInput) {
        chatSearchInput.placeholder = 'Search chats…';
        chatSearchInput.focus();
      }
      runChatSearch();
    } else {
      if (chatSearchInput) chatSearchInput.value = '';
      searchResultsEl.classList.add('hidden');
      searchResultsEl.replaceChildren();
      filterLocalMessagesFallback('');
    }
  }

  openChatSearchBtn?.addEventListener('click', () => toggleSearch());
  closeChatSearchBtn?.addEventListener('click', () => toggleSearch(false));
  chatSearchInput?.addEventListener('input', runChatSearch);

  document.addEventListener('click', (e) => {
    if (
      !menuPopover.classList.contains('hidden') &&
      !menuPopover.contains(e.target) &&
      (!activeMenuTrigger || !activeMenuTrigger.contains(e.target))
    ) {
      closeMenu();
    }
    if (!summaryPopover.classList.contains('hidden') && !summaryPopover.contains(e.target)) {
      closeSummaryPopover();
    }
  });

  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') {
      closeMenu();
      closeSummaryPopover();
      if (chatFindBar && !chatFindBar.classList.contains('hidden')) {
        toggleSearch(false);
      }
    }
  });

  syncHeaderTitle();

  return {
    refreshThreads,
    selectThread,
    startNewChat,
    startSkillThread,
    recordTurn,
    toggleSearch,
    focusSearch: () => toggleSearch(true),
    getCurrentThread: () => currentThread,
  };
}
