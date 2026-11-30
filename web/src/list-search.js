/**
 * Client-side list search (Reminders, Inbox, Skills) with "/" shortcut
 * and Memory grouping by kind (Profile, People, Places, Topics, Daily, Notes).
 */

import { createIcon } from './icons.js';

export const SEARCH_QUERY_LIMIT = 200;

export const MEMORY_KIND_SECTIONS = Object.freeze([
  { kind: 'profile', label: 'Profile', icon: 'user' },
  { kind: 'person', label: 'People', icon: 'people' },
  { kind: 'place', label: 'Places', icon: 'pin' },
  { kind: 'topic', label: 'Topics', icon: 'book' },
  { kind: 'daily', label: 'Daily', icon: 'clock' },
  { kind: 'note', label: 'Notes', icon: 'files' },
]);

const KIND_ALIASES = Object.freeze({
  profile: 'profile',
  person: 'person',
  people: 'person',
  place: 'place',
  places: 'place',
  topic: 'topic',
  topics: 'topic',
  daily: 'daily',
  note: 'note',
  notes: 'note',
});

/**
 * Normalize a memory kind value to one of: profile | person | place | topic | daily | note.
 *
 * @param {unknown} rawKind
 * @returns {'profile' | 'person' | 'place' | 'topic' | 'daily' | 'note'}
 */
export function normalizeMemoryKind(rawKind) {
  if (typeof rawKind !== 'string') return 'note';
  const cleaned = rawKind.trim().toLowerCase();
  return KIND_ALIASES[cleaned] || 'note';
}

/**
 * Group memory notes into ordered kind sections:
 * Profile, People, Places, Topics, Daily, Notes.
 *
 * @param {Array<Record<string, any>>} [notes]
 * @returns {Array<{ kind: string, label: string, icon: string, notes: Array<Record<string, any>> }>}
 */
export function groupMemoryByKind(notes = []) {
  const buckets = new Map(MEMORY_KIND_SECTIONS.map((sec) => [sec.kind, []]));
  if (Array.isArray(notes)) {
    for (const note of notes) {
      if (!note || typeof note !== 'object') continue;
      const kind = normalizeMemoryKind(note.kind);
      buckets.get(kind).push({ ...note, kind });
    }
  }
  return MEMORY_KIND_SECTIONS.map((sec) => ({
    ...sec,
    notes: buckets.get(sec.kind) || [],
  }));
}

/**
 * Normalize a search query string.
 *
 * @param {unknown} value
 * @returns {string}
 */
export function normalizeListQuery(value) {
  return String(value ?? '')
    .replace(/\0/g, '')
    .trim()
    .slice(0, SEARCH_QUERY_LIMIT);
}

function matchesTextFields(fields, normalizedQuery) {
  if (!normalizedQuery) return true;
  const needle = normalizedQuery.toLowerCase();
  return fields.some((f) => String(f ?? '').toLowerCase().includes(needle));
}

/**
 * Filter reminders client-side by title and details/notes.
 *
 * @param {Array<Record<string, any>>} reminders
 * @param {string} query
 * @returns {Array<Record<string, any>>}
 */
export function filterReminders(reminders = [], query = '') {
  const list = Array.isArray(reminders) ? reminders : [];
  const q = normalizeListQuery(query);
  if (!q) return list;
  return list.filter((r) =>
    matchesTextFields([r?.title, r?.body, r?.notes, r?.note, r?.repeat], q)
  );
}

/**
 * Filter inbox messages client-side by subject, preview, and sender.
 *
 * @param {Array<Record<string, any>>} messages
 * @param {string} query
 * @returns {Array<Record<string, any>>}
 */
export function filterInboxMessages(messages = [], query = '') {
  const list = Array.isArray(messages) ? messages : [];
  const q = normalizeListQuery(query);
  if (!q) return list;
  return list.filter((m) =>
    matchesTextFields([m?.subject, m?.preview, m?.from, m?.text], q)
  );
}

/**
 * Filter skills client-side by title/name, description, and prompt/markdown.
 *
 * @param {Array<Record<string, any>>} skills
 * @param {string} query
 * @returns {Array<Record<string, any>>}
 */
export function filterSkills(skills = [], query = '') {
  const list = Array.isArray(skills) ? skills : [];
  const q = normalizeListQuery(query);
  if (!q) return list;
  return list.filter((s) =>
    matchesTextFields([s?.title, s?.name, s?.description, s?.prompt, s?.markdown], q)
  );
}

/**
 * Check whether a keyboard event originated inside an editable field.
 *
 * @param {any} target
 * @returns {boolean}
 */
export function isEditableTarget(target) {
  if (!target || typeof target !== 'object') return false;
  const tag = String(target.tagName ?? '').toUpperCase();
  if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return true;
  if (target.isContentEditable === true) return true;
  if (typeof target.closest === 'function' && target.closest('[contenteditable="true"]')) {
    return true;
  }
  return false;
}

/**
 * Return true if pressing "/" should focus the active view's search field.
 *
 * @param {{
 *   key?: string,
 *   defaultPrevented?: boolean,
 *   metaKey?: boolean,
 *   ctrlKey?: boolean,
 *   altKey?: boolean,
 *   isComposing?: boolean,
 *   target?: any,
 * }} event
 * @returns {boolean}
 */
export function shouldFocusSearchOnSlash(event) {
  if (!event || event.defaultPrevented || event.isComposing) return false;
  if (event.metaKey || event.ctrlKey || event.altKey) return false;
  if (event.key !== '/') return false;
  return !isEditableTarget(event.target);
}

/**
 * Mount a Hearth client-side search field inside `container`.
 *
 * @param {{
 *   container: HTMLElement | null,
 *   label: string,
 *   placeholder?: string,
 *   onChange: (query: string) => void,
 * }} options
 */
export function mountListSearchBar({ container, label, placeholder, onChange }) {
  if (!container) {
    return {
      getQuery: () => '',
      setQuery: () => {},
      setCount: () => {},
      focus: () => false,
    };
  }

  container.setAttribute('role', 'search');
  container.setAttribute('aria-label', label);
  container.classList.add('list-search');

  const field = document.createElement('div');
  field.className = 'list-search__field';

  const iconEl = createIcon('search', 16);

  const input = document.createElement('input');
  input.type = 'search';
  input.className = 'list-search__input';
  input.placeholder = placeholder || `${label}… (press / to focus)`;
  input.maxLength = SEARCH_QUERY_LIMIT;
  input.autocomplete = 'off';
  input.setAttribute('aria-label', label);
  input.setAttribute('aria-keyshortcuts', '/');

  const clearBtn = document.createElement('button');
  clearBtn.type = 'button';
  clearBtn.className = 'icon-button list-search__clear hidden';
  clearBtn.setAttribute('aria-label', 'Clear search');
  clearBtn.title = 'Clear search';
  clearBtn.append(createIcon('x', 15));

  const countSpan = document.createElement('span');
  countSpan.className = 'list-search__count';
  countSpan.setAttribute('role', 'status');
  countSpan.setAttribute('aria-live', 'polite');

  field.append(iconEl, input, clearBtn);
  container.replaceChildren(field, countSpan);

  let currentQuery = '';

  function handleChange() {
    const next = normalizeListQuery(input.value);
    clearBtn.classList.toggle('hidden', !input.value);
    if (next === currentQuery) return;
    currentQuery = next;
    onChange(currentQuery);
  }

  input.addEventListener('input', handleChange);
  input.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && input.value) {
      e.stopPropagation();
      input.value = '';
      handleChange();
    }
  });

  clearBtn.addEventListener('click', () => {
    input.value = '';
    handleChange();
    input.focus();
  });

  return {
    getQuery: () => currentQuery,
    setQuery(val) {
      input.value = String(val ?? '');
      currentQuery = normalizeListQuery(input.value);
      clearBtn.classList.toggle('hidden', !input.value);
    },
    setCount(shown, total) {
      if (!currentQuery) {
        countSpan.textContent = '';
        return;
      }
      countSpan.textContent =
        shown === 1 ? `1 of ${total} match` : `${shown} of ${total} matches`;
    },
    focus() {
      input.focus();
      input.select?.();
      return true;
    },
  };
}
