/**
 * Pure, dependency-free helpers for Hearth web UI:
 * - WMO weather code -> human condition text & icon name
 * - Repeat schedule labels
 * - Artifact title & kind inference
 * - Never-save-private rule for assistant replies
 * - Safe web search link extraction
 * - Relative time formatting & redacted Inbox summary prompt builder
 */

import { redact } from './redact.js';

export const DEFAULT_WEATHER_LOCATION = {
  lat: 47.68,
  lon: -122.15,
  label: 'Redmond, WA',
};

const WMO_TEXT_BY_CODE = {
  0: 'Clear sky',
  1: 'Mostly clear',
  2: 'Partly cloudy',
  3: 'Overcast',
  45: 'Foggy',
  48: 'Depositing rime fog',
  51: 'Light drizzle',
  53: 'Drizzle',
  55: 'Dense drizzle',
  56: 'Light freezing drizzle',
  57: 'Freezing drizzle',
  61: 'Light rain',
  63: 'Rain',
  65: 'Heavy rain',
  66: 'Light freezing rain',
  67: 'Freezing rain',
  71: 'Light snow',
  73: 'Snow',
  75: 'Heavy snow',
  77: 'Snow grains',
  80: 'Light rain showers',
  81: 'Rain showers',
  82: 'Heavy rain showers',
  85: 'Light snow showers',
  86: 'Snow showers',
  95: 'Thunderstorm',
  96: 'Thunderstorm with hail',
  99: 'Heavy thunderstorm with hail',
};

/**
 * Convert an Open-Meteo WMO weather interpretation code into readable text.
 *
 * @param {unknown} code
 * @returns {string}
 */
export function wmoCodeToText(code) {
  if (code === null || code === undefined || code === '') return 'Unknown';
  const num = Number(code);
  if (!Number.isFinite(num)) return 'Unknown';
  const rounded = Math.trunc(num);
  if (Object.prototype.hasOwnProperty.call(WMO_TEXT_BY_CODE, rounded)) {
    return WMO_TEXT_BY_CODE[rounded];
  }
  if (rounded >= 51 && rounded <= 67) return 'Rain';
  if (rounded >= 71 && rounded <= 77) return 'Snow';
  if (rounded >= 80 && rounded <= 82) return 'Rain showers';
  if (rounded >= 85 && rounded <= 86) return 'Snow showers';
  if (rounded >= 95 && rounded <= 99) return 'Thunderstorm';
  return 'Unknown';
}

/**
 * Map a WMO code to an icon name in src/icons.js.
 *
 * @param {unknown} code
 * @returns {string}
 */
export function wmoCodeToIcon(code) {
  const num = Number(code);
  if (!Number.isFinite(num)) return 'cloud';
  if (num === 0 || num === 1) return 'sun';
  if (num >= 95) return 'zap';
  if ((num >= 71 && num <= 77) || num === 85 || num === 86) return 'snowflake';
  if ((num >= 51 && num <= 67) || (num >= 80 && num <= 82)) return 'cloud-rain';
  return 'cloud';
}

const REPEAT_LABELS = {
  none: '',
  daily: 'Daily',
  weekdays: 'Weekdays',
  weekly: 'Weekly',
  monthly: 'Monthly',
};

/**
 * Return a human-readable repeat chip label, or empty string for non-repeating ('none').
 *
 * @param {unknown} repeat
 * @returns {string}
 */
export function formatRepeatLabel(repeat) {
  if (typeof repeat !== 'string') return '';
  const key = repeat.trim().toLowerCase();
  if (!key || key === 'none') return '';
  return REPEAT_LABELS[key] || `${key.charAt(0).toUpperCase()}${key.slice(1)}`;
}

export function getUpcomingReminders(reminders, now) {
  return reminders.filter(
    (reminder) => reminder.status === 'scheduled' && Date.parse(reminder.due_at) > now.getTime()
  );
}

const LIST_LINE_RE = /^[ \t]*(?:[*-]|\d+[.)])\s+\S/m;

/**
 * Infer artifact kind from reply markdown: 'plan' if it contains a list, else 'note'.
 *
 * @param {unknown} content
 * @returns {'plan' | 'note'}
 */
export function inferArtifactKind(content) {
  const text = String(content ?? '').replace(/\r\n?/g, '\n');
  return LIST_LINE_RE.test(text) ? 'plan' : 'note';
}

/**
 * Infer artifact title from the first non-empty line of a reply (<= 200 chars).
 *
 * @param {unknown} content
 * @returns {string}
 */
export function inferArtifactTitle(content) {
  const lines = String(content ?? '')
    .replace(/\r\n?/g, '\n')
    .split('\n');
  for (const raw of lines) {
    const cleaned = raw
      .replace(/^\s*#{1,6}\s+/, '')
      .replace(/^\s*(?:[*-]|\d+[.)])\s+/, '')
      .replace(/\*\*\*(.+?)\*\*\*/g, '$1')
      .replace(/\*\*(.+?)\*\*/g, '$1')
      .replace(/(?<!\*)\*([^*\n]+)\*(?!\*)/g, '$1')
      .replace(/`([^`\n]+)`/g, '$1')
      .trim();
    if (cleaned) {
      return cleaned.slice(0, 200);
    }
  }
  return 'Saved note';
}

/**
 * Enforce the never-save-private rule:
 * Replies whose route was local or private (including keep-on-device, offline fallback,
 * sensitive prompts, or redact_then_cloud replies containing locally reinserted PII)
 * must never be saved to Sprite artifacts.
 *
 * @param {unknown} replyOrRoute
 * @returns {boolean}
 */
export function canSaveReplyAsArtifact(replyOrRoute) {
  if (!replyOrRoute) return false;

  if (typeof replyOrRoute === 'string') {
    const r = replyOrRoute.trim().toLowerCase();
    if (!r || r === 'local' || r === 'private' || r === 'redact_then_cloud' || r === 'offline_fallback') {
      return false;
    }
    return r === 'cloud' || r === 'hybrid';
  }

  if (typeof replyOrRoute !== 'object') return false;

  const obj = /** @type {Record<string, any>} */ (replyOrRoute);

  if (typeof obj.text === 'string' && !obj.text.trim()) {
    return false;
  }

  if (
    obj.private === true ||
    obj.isPrivate === true ||
    obj.keepOnDevice === true ||
    obj.sensitive === true ||
    obj.classifier?.sensitive === true
  ) {
    return false;
  }

  const route = String(
    obj.route ?? obj.routeDecision?.route ?? obj.intended_route ?? ''
  )
    .trim()
    .toLowerCase();

  if (
    !route ||
    route === 'local' ||
    route === 'private' ||
    route === 'redact_then_cloud'
  ) {
    return false;
  }

  const actualSide = String(obj.actualSide ?? obj.actual_side ?? '')
    .trim()
    .toLowerCase();
  if (actualSide === 'offline_fallback' || actualSide === 'redacted_cloud') {
    return false;
  }

  const ruleId = String(obj.routeDecision?.rule_id ?? obj.rule_id ?? '')
    .trim()
    .toLowerCase();
  if (
    ruleId === 'user_keep_on_device' ||
    ruleId === 'offline_fallback' ||
    ruleId === 'sensitive_low_local' ||
    ruleId === 'sensitive_high_redact_cloud'
  ) {
    return false;
  }

  return route === 'cloud' || route === 'hybrid';
}

/**
 * Format an ISO timestamp as a concise relative string (e.g. 'Just now', '12m ago', '3h ago', 'Yesterday').
 *
 * @param {string | null | undefined} isoString
 * @param {Date} [now]
 * @returns {string}
 */
export function formatRelativeTime(isoString, now = new Date()) {
  if (!isoString) return '';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return String(isoString).slice(0, 16);

  const diffMs = now.getTime() - date.getTime();
  const diffSec = Math.round(diffMs / 1000);
  if (diffSec < 45) return 'Just now';
  const diffMin = Math.round(diffSec / 60);
  if (diffMin < 60) return `${diffMin}m ago`;
  const diffHr = Math.round(diffMin / 60);
  if (diffHr < 24) return `${diffHr}h ago`;
  const diffDays = Math.round(diffHr / 24);
  if (diffDays === 1) return 'Yesterday';
  if (diffDays < 7) return `${diffDays}d ago`;

  try {
    return date.toLocaleDateString([], { month: 'short', day: 'numeric' });
  } catch {
    return date.toISOString().slice(0, 10);
  }
}

/**
 * Build a redacted summary prompt for an inbox email so email PII is treated as sensitive
 * and redacted before any cloud model call.
 *
 * @param {{ from?: string, subject?: string, text?: string, preview?: string }} message
 * @returns {{ prompt: string, mapping: Record<string, string> }}
 */
export function buildRedactedEmailPrompt(message = {}) {
  const fromLine = message.from ? `From: ${String(message.from).trim()}` : '';
  const subjectLine = message.subject
    ? `Subject: ${String(message.subject).trim()}`
    : 'Subject: (No subject)';
  const rawBody = String(message.text || message.preview || '').trim().slice(0, 1600);

  const combined = [fromLine, subjectLine, rawBody ? `\n${rawBody}` : '']
    .filter(Boolean)
    .join('\n');
  const { redacted, mapping } = redact(combined);

  const prompt = `Summarize and plan any next steps for this private email:\n${redacted}`;
  return { prompt, mapping };
}
