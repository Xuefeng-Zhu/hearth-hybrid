/**
 * Approval cards & pure validation helpers for cloud tool proposals:
 * - create_reminder { title, due_at, repeat? }
 * - save_memory { key, value, kind }
 *
 * Neither tool is ever executed automatically by the model loop; user click
 * on Approve is required to persist via SpriteClient.
 */

import { iconMarkup } from './icons.js';
import { formatRepeatLabel } from './hearth-helpers.js';

export const VALID_REMINDER_REPEATS = Object.freeze([
  'none',
  'daily',
  'weekdays',
  'weekly',
  'monthly',
]);

export const VALID_MEMORY_KINDS = Object.freeze([
  'note',
  'profile',
  'person',
  'place',
  'topic',
  'daily',
]);

export const MEMORY_KIND_LABELS = Object.freeze({
  profile: 'Profile',
  person: 'People',
  place: 'Places',
  topic: 'Topics',
  daily: 'Daily',
  note: 'Notes',
});

/**
 * Validate and normalize proposed approval tool arguments.
 *
 * @param {string} toolName
 * @param {Record<string, any> | null | undefined} rawArgs
 * @returns {{ ok: true, value: Record<string, any> } | { ok: false, error: string }}
 */
export function validateApprovalArgs(toolName, rawArgs = {}) {
  const args = rawArgs && typeof rawArgs === 'object' ? rawArgs : {};

  if (toolName === 'create_reminder') {
    const title = String(args.title ?? '').trim();
    if (!title) {
      return { ok: false, error: 'Reminder title is required.' };
    }
    if (title.length > 200) {
      return { ok: false, error: 'Reminder title must be 200 characters or fewer.' };
    }

    const rawDue = String(args.due_at ?? '').trim();
    if (!rawDue) {
      return { ok: false, error: 'Reminder due date/time (ISO-8601) is required.' };
    }
    const parsedMs = Date.parse(rawDue);
    if (!Number.isFinite(parsedMs)) {
      return { ok: false, error: 'Reminder due_at must be a valid ISO-8601 timestamp.' };
    }
    const due_at = new Date(parsedMs).toISOString();

    const rawRepeat =
      args.repeat === undefined || args.repeat === null || String(args.repeat).trim() === ''
        ? 'none'
        : String(args.repeat).trim().toLowerCase();
    if (!VALID_REMINDER_REPEATS.includes(rawRepeat)) {
      return {
        ok: false,
        error: `Repeat must be one of: ${VALID_REMINDER_REPEATS.join(', ')}.`,
      };
    }

    return {
      ok: true,
      value: {
        title,
        due_at,
        repeat: rawRepeat,
      },
    };
  }

  if (toolName === 'save_memory') {
    const key = String(args.key ?? '').trim();
    if (!key) {
      return { ok: false, error: 'Memory key is required.' };
    }
    if (key.length > 120) {
      return { ok: false, error: 'Memory key must be 120 characters or fewer.' };
    }

    const value = String(args.value ?? '').trim();
    if (!value) {
      return { ok: false, error: 'Memory note value is required.' };
    }
    if (value.length > 20000) {
      return { ok: false, error: 'Memory note is too long.' };
    }

    const rawKind =
      args.kind === undefined || args.kind === null || String(args.kind).trim() === ''
        ? 'note'
        : String(args.kind).trim().toLowerCase();
    if (!VALID_MEMORY_KINDS.includes(rawKind)) {
      return {
        ok: false,
        error: `Memory kind must be one of: ${VALID_MEMORY_KINDS.join(', ')}.`,
      };
    }

    return {
      ok: true,
      value: {
        key,
        value,
        kind: rawKind,
      },
    };
  }

  return { ok: false, error: `Unsupported approval tool: ${String(toolName ?? '')}` };
}

export function isoToDatetimeLocal(isoString) {
  if (!isoString) return '';
  const d = new Date(isoString);
  if (Number.isNaN(d.getTime())) return '';
  const local = new Date(d.getTime() - d.getTimezoneOffset() * 60000);
  return local.toISOString().slice(0, 16);
}

function formatReadableDue(isoString) {
  if (!isoString) return 'Not set';
  const d = new Date(isoString);
  if (Number.isNaN(d.getTime())) return String(isoString);
  try {
    return d.toLocaleString([], {
      month: 'short',
      day: 'numeric',
      year: 'numeric',
      hour: 'numeric',
      minute: '2-digit',
    });
  } catch {
    return d.toISOString();
  }
}

/**
 * Build an interactive Approval card DOM element for a `create_reminder` or `save_memory` tool call.
 *
 * @param {{ name: string, title?: string, due_at?: string, repeat?: string, key?: string, value?: string, kind?: string }} proposal
 * @param {{
 *   spriteApi: any,
 *   onApproved?: (toolName: string, result: any) => Promise<void> | void,
 *   showToast?: (opts: { message: string, checkpointId?: string | null, onUndone?: () => void, durationMs?: number }) => void,
 * }} [options]
 * @returns {HTMLElement}
 */
export function buildApprovalCard(proposal = {}, options = {}) {
  const { spriteApi, onApproved, showToast } = options;
  const toolName = proposal.name === 'save_memory' ? 'save_memory' : 'create_reminder';
  const isReminder = toolName === 'create_reminder';

  let draft = isReminder
    ? {
        title: String(proposal.title ?? '').trim(),
        due_at: String(proposal.due_at ?? '').trim(),
        repeat: VALID_REMINDER_REPEATS.includes(String(proposal.repeat ?? '').toLowerCase())
          ? String(proposal.repeat).toLowerCase()
          : 'none',
      }
    : {
        key: String(proposal.key ?? '').trim(),
        value: String(proposal.value ?? '').trim(),
        kind: VALID_MEMORY_KINDS.includes(String(proposal.kind ?? '').toLowerCase())
          ? String(proposal.kind).toLowerCase()
          : 'note',
      };

  let editing = false;
  let settled = false;

  const card = document.createElement('div');
  card.className = 'tool-draft-card approval-card card';
  card.dataset.tool = toolName;

  const header = document.createElement('div');
  header.className = 'tool-draft-card__header';

  const titleWrap = document.createElement('div');
  titleWrap.className = 'tool-draft-card__title';
  titleWrap.innerHTML = `${iconMarkup(isReminder ? 'bell' : 'book', 16)}<span>${
    isReminder ? 'Reminder proposal' : 'Memory proposal'
  }</span>`;

  const statusBadge = document.createElement('span');
  statusBadge.className = 'badge badge--redacted';
  statusBadge.textContent = 'Needs approval';

  header.append(titleWrap, statusBadge);

  const summaryEl = document.createElement('dl');
  summaryEl.className = 'approval-card__summary';

  const editFields = document.createElement('div');
  editFields.className = 'tool-draft-card__fields hidden';

  let titleInput = null;
  let dueInput = null;
  let repeatSelect = null;
  let keyInput = null;
  let kindSelect = null;
  let valueInput = null;

  if (isReminder) {
    const tLabel = document.createElement('label');
    tLabel.className = 'field-group';
    const tSpan = document.createElement('span');
    tSpan.textContent = 'Title';
    titleInput = document.createElement('input');
    titleInput.type = 'text';
    titleInput.name = 'title';
    titleInput.value = draft.title;
    tLabel.append(tSpan, titleInput);

    const dLabel = document.createElement('label');
    dLabel.className = 'field-group';
    const dSpan = document.createElement('span');
    dSpan.textContent = 'Due';
    dueInput = document.createElement('input');
    dueInput.type = 'datetime-local';
    dueInput.name = 'due_at';
    dueInput.value = isoToDatetimeLocal(draft.due_at);
    dLabel.append(dSpan, dueInput);

    const rLabel = document.createElement('label');
    rLabel.className = 'field-group';
    const rSpan = document.createElement('span');
    rSpan.textContent = 'Repeat';
    repeatSelect = document.createElement('select');
    repeatSelect.name = 'repeat';
    for (const rep of VALID_REMINDER_REPEATS) {
      const opt = document.createElement('option');
      opt.value = rep;
      opt.textContent = rep === 'none' ? 'Does not repeat' : formatRepeatLabel(rep);
      repeatSelect.append(opt);
    }
    repeatSelect.value = draft.repeat;
    rLabel.append(rSpan, repeatSelect);

    editFields.append(tLabel, dLabel, rLabel);
  } else {
    const kLabel = document.createElement('label');
    kLabel.className = 'field-group';
    const kSpan = document.createElement('span');
    kSpan.textContent = 'Key';
    keyInput = document.createElement('input');
    keyInput.type = 'text';
    keyInput.name = 'key';
    keyInput.value = draft.key;
    kLabel.append(kSpan, keyInput);

    const kindLabel = document.createElement('label');
    kindLabel.className = 'field-group';
    const kindSpan = document.createElement('span');
    kindSpan.textContent = 'Kind';
    kindSelect = document.createElement('select');
    kindSelect.name = 'kind';
    for (const k of VALID_MEMORY_KINDS) {
      const opt = document.createElement('option');
      opt.value = k;
      opt.textContent = MEMORY_KIND_LABELS[k] || k;
      kindSelect.append(opt);
    }
    kindSelect.value = draft.kind;
    kindLabel.append(kindSpan, kindSelect);

    const vLabel = document.createElement('label');
    vLabel.className = 'field-group';
    const vSpan = document.createElement('span');
    vSpan.textContent = 'Note';
    valueInput = document.createElement('textarea');
    valueInput.name = 'value';
    valueInput.rows = 3;
    valueInput.value = draft.value;
    vLabel.append(vSpan, valueInput);

    editFields.append(kLabel, kindLabel, vLabel);
  }

  function renderSummary() {
    summaryEl.replaceChildren();
    const pairs = isReminder
      ? [
          ['Title', draft.title || '—'],
          ['Due', formatReadableDue(draft.due_at)],
          ['Repeat', formatRepeatLabel(draft.repeat) || 'Does not repeat'],
        ]
      : [
          ['Key', draft.key || '—'],
          ['Kind', MEMORY_KIND_LABELS[draft.kind] || draft.kind],
          ['Note', draft.value || '—'],
        ];
    for (const [dtText, ddText] of pairs) {
      const dt = document.createElement('dt');
      dt.textContent = dtText;
      const dd = document.createElement('dd');
      dd.textContent = ddText;
      summaryEl.append(dt, dd);
    }
  }

  function syncDraftFromInputs() {
    if (isReminder) {
      const localVal = dueInput.value.trim();
      let nextDue = draft.due_at;
      if (localVal) {
        const parsed = new Date(localVal);
        if (!Number.isNaN(parsed.getTime())) {
          nextDue = parsed.toISOString();
        }
      }
      draft = {
        title: titleInput.value.trim(),
        due_at: nextDue,
        repeat: repeatSelect.value || 'none',
      };
    } else {
      draft = {
        key: keyInput.value.trim(),
        kind: kindSelect.value || 'note',
        value: valueInput.value.trim(),
      };
    }
  }

  const feedback = document.createElement('p');
  feedback.className = 'tool-draft-card__status hidden';
  feedback.setAttribute('role', 'status');

  const footer = document.createElement('div');
  footer.className = 'tool-draft-card__actions';

  const declineBtn = document.createElement('button');
  declineBtn.type = 'button';
  declineBtn.className = 'btn-ghost btn-sm';
  declineBtn.dataset.action = 'decline';
  declineBtn.textContent = 'Decline';

  const editBtn = document.createElement('button');
  editBtn.type = 'button';
  editBtn.className = 'btn-secondary btn-sm';
  editBtn.dataset.action = 'edit';
  editBtn.innerHTML = `${iconMarkup('edit', 14)}<span>Edit</span>`;

  const approveBtn = document.createElement('button');
  approveBtn.type = 'button';
  approveBtn.className = 'btn-primary btn-sm';
  approveBtn.dataset.action = 'approve';
  approveBtn.innerHTML = `${iconMarkup('check', 14)}<span>Approve</span>`;

  function setEditing(nextEditing) {
    editing = nextEditing;
    summaryEl.classList.toggle('hidden', editing);
    editFields.classList.toggle('hidden', !editing);
    editBtn.innerHTML = editing
      ? `<span>Done editing</span>`
      : `${iconMarkup('edit', 14)}<span>Edit</span>`;
    if (editing) {
      if (isReminder && !dueInput.value && draft.due_at) {
        dueInput.value = isoToDatetimeLocal(draft.due_at);
      }
      (titleInput || keyInput)?.focus();
    } else {
      syncDraftFromInputs();
      renderSummary();
    }
  }

  function setControlsDisabled(disabled) {
    declineBtn.disabled = disabled;
    editBtn.disabled = disabled;
    approveBtn.disabled = disabled;
    editFields.querySelectorAll('input, select, textarea').forEach((el) => {
      el.disabled = disabled;
    });
  }

  editBtn.addEventListener('click', () => {
    if (settled) return;
    feedback.classList.add('hidden');
    setEditing(!editing);
  });

  declineBtn.addEventListener('click', () => {
    if (settled) return;
    settled = true;
    setEditing(false);
    setControlsDisabled(true);
    statusBadge.className = 'badge badge--offline';
    statusBadge.textContent = 'Declined';
    feedback.textContent = 'Declined — no changes were made.';
    feedback.classList.remove('hidden', 'tool-draft-card__status--error');
    footer.classList.add('hidden');
  });

  approveBtn.addEventListener('click', async () => {
    if (settled) return;
    if (editing) {
      syncDraftFromInputs();
    }
    const validation = validateApprovalArgs(toolName, draft);
    if (!validation.ok) {
      if (!editing) setEditing(true);
      feedback.textContent = validation.error;
      feedback.classList.remove('hidden');
      feedback.classList.add('tool-draft-card__status--error');
      return;
    }

    draft = validation.value;
    renderSummary();
    if (editing) {
      setEditing(false);
    }

    if (!spriteApi) {
      feedback.textContent = 'Connect Sprite backend to apply this approval.';
      feedback.classList.remove('hidden');
      feedback.classList.add('tool-draft-card__status--error');
      return;
    }

    setControlsDisabled(true);
    feedback.textContent = isReminder ? 'Scheduling reminder…' : 'Saving memory note…';
    feedback.classList.remove('hidden', 'tool-draft-card__status--error');

    try {
      const result = isReminder
        ? await spriteApi.createReminder({
            title: draft.title,
            due_at: draft.due_at,
            repeat: draft.repeat,
          })
        : await spriteApi.putMemory({
            key: draft.key,
            value: draft.value,
            kind: draft.kind,
            tags: [],
            private: false,
          });

      settled = true;
      statusBadge.className = 'badge badge--on-device';
      statusBadge.textContent = 'Approved';
      feedback.textContent = isReminder
        ? `Scheduled "${draft.title}".`
        : `Saved "${draft.key}" to ${MEMORY_KIND_LABELS[draft.kind] || 'Memory'}.`;
      footer.classList.add('hidden');

      if (typeof onApproved === 'function') {
        await onApproved(toolName, result);
      }
      if (typeof showToast === 'function') {
        showToast({
          message: isReminder ? `Scheduled "${draft.title}"` : `Saved note "${draft.key}"`,
          checkpointId: result?.checkpoint_id || null,
          onUndone: () => {
            statusBadge.className = 'badge badge--offline';
            statusBadge.textContent = 'Undone';
            feedback.textContent = 'Change undone via Timeline.';
          },
        });
      }
    } catch (err) {
      setControlsDisabled(false);
      const status = err?.status;
      if (status === 404 || status === 401) {
        feedback.textContent = 'Sprite backend could not complete this action right now.';
      } else {
        feedback.textContent = err?.detail || err?.message || 'Action unavailable right now.';
      }
      feedback.classList.remove('hidden');
      feedback.classList.add('tool-draft-card__status--error');
    }
  });

  renderSummary();
  footer.append(declineBtn, editBtn, approveBtn);
  card.append(header, summaryEl, editFields, feedback, footer);
  return card;
}
