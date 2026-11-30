/**
 * Deterministic local redaction & placeholder restoration per shared/redaction.md.
 * Pure JS (no external dependencies).
 */

const HEALTH_TERMS = [
  // Multi-word terms first (sorted longest-first below)
  'high blood pressure',
  'lactose intolerance',
  'gluten intolerance',
  'shellfish allergy',
  'peanut allergy',
  'prescription',
  'hypertension',
  'amoxicillin',
  'depression',
  'lisinopril',
  'albuterol',
  'ibuprofen',
  'metformin',
  'diabetes',
  'migraine',
  'adderall',
  'anxiety',
  'inhaler',
  'insulin',
  'ritalin',
  'therapy',
  'asthma',
  'biopsy',
  'eczema',
  'epipen',
  'zoloft',
  'adhd',
  'mri',
];

const PERSON_STOPWORDS = new Set([
  // Days of week
  'Monday',
  'Tuesday',
  'Wednesday',
  'Thursday',
  'Friday',
  'Saturday',
  'Sunday',
  // Months
  'January',
  'February',
  'March',
  'April',
  'May',
  'June',
  'July',
  'August',
  'September',
  'October',
  'November',
  'December',
  // Common sentence starters / imperative verbs
  'Please',
  'Remind',
  'Plan',
  'Create',
  'Schedule',
  'Check',
  'Draft',
  'Help',
  'Give',
  'Make',
  'Write',
  'Send',
  'Email',
  'Call',
  'Drop',
  'Pack',
  'Ask',
  'The',
  'This',
  'That',
  'Our',
  'My',
  'Your',
  'We',
  'Keep',
  'Save',
  'Add',
  'Set',
  'Show',
  'List',
  'Find',
  'Tell',
]);

function escapeRegex(str) {
  return str.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

const HEALTH_REGEX = new RegExp(
  `\\b(?:${[...HEALTH_TERMS]
    .sort((a, b) => b.length - a.length)
    .map(escapeRegex)
    .join('|')})\\b`,
  'gi'
);

const EMAIL_REGEX = /\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b/g;
const ACCESS_CODE_REGEX =
  /\b((?:(?:garage(?:\s+door)?|door|alarm|gate|access|pin)\s+code|pin)(?:\s+is)?(?:\s*[:=#]\s*|\s+)["']?)([0-9]{3,12})(?![A-Za-z0-9_-])/gi;
const PHONE_REGEX =
  /(?:\+\d{1,3}[\s.-]?)?(?:\(\d{3}\)|\d{3})[\s.-]?\d{3}[\s.-]?\d{4}\b/g;
const ADDRESS_REGEX =
  /\b\d{1,5}\s+(?:[A-Z][a-zA-Z0-9]+\s+){1,3}(?:Street|St|Avenue|Ave|Road|Rd|Boulevard|Blvd|Drive|Dr|Lane|Ln|Court|Ct|Way|Terrace|Ter|Place|Pl)\.?\b/g;
const MONEY_REGEX =
  /(?:(?:\$|USD\s*)\d{1,3}(?:,\d{3})*(?:\.\d{2})?|\b\d{1,3}(?:,\d{3})*(?:\.\d{2})?\s*(?:dollars|USD)\b)/g;

const PERSON_TITLE_REGEX =
  /\b(?:Dr|Mr|Mrs|Ms|Prof)\.?\s+[A-Z][a-z]+(?:\s+[A-Z][a-z]+)?\b/g;
const CAPITALIZED_RUN_REGEX = /\b(?:[A-Z][a-z]+\s+)+[A-Z][a-z]+\b/g;

// Matches either an already-inserted placeholder (to skip) or a target pattern.
const PLACEHOLDER_TOKEN = /\[[A-Z]+_\d+\]/;

export function containsNumericAccessCode(text) {
  return String(text ?? '').search(ACCESS_CODE_REGEX) !== -1;
}

/**
 * Redact sensitive entities from text using deterministic passes defined in shared/redaction.md.
 *
 * @param {string} text
 * @returns {{ redacted: string, mapping: Record<string, string>, counts: Record<string, number> }}
 */
export function redact(text) {
  let result = String(text ?? '');
  const mapping = {};
  const counts = {
    EMAIL: 0,
    CODE: 0,
    PHONE: 0,
    ADDRESS: 0,
    MONEY: 0,
    HEALTH: 0,
    PERSON: 0,
  };
  // Per-category deduplication: normalized value -> placeholder
  const seen = {
    EMAIL: new Map(),
    CODE: new Map(),
    PHONE: new Map(),
    ADDRESS: new Map(),
    MONEY: new Map(),
    HEALTH: new Map(),
    PERSON: new Map(),
  };

  function getPlaceholder(category, rawMatch, caseInsensitive = false) {
    const key = caseInsensitive ? rawMatch.toLowerCase() : rawMatch;
    const catMap = seen[category];
    if (catMap.has(key)) {
      return catMap.get(key);
    }
    counts[category] += 1;
    const placeholder = `[${category}_${counts[category]}]`;
    catMap.set(key, placeholder);
    mapping[placeholder] = rawMatch;
    return placeholder;
  }

  function applyPass(regex, category, { caseInsensitive = false, preservePrefix = false } = {}) {
    // Split on existing placeholders so we never match inside them.
    const segments = result.split(/(\[[A-Z]+_\d+\])/g);
    for (let i = 0; i < segments.length; i += 1) {
      if (PLACEHOLDER_TOKEN.test(segments[i])) continue;
      segments[i] = segments[i].replace(regex, (match, prefix, value) => {
        if (preservePrefix) {
          return prefix + getPlaceholder(category, value, caseInsensitive);
        }
        return getPlaceholder(category, match, caseInsensitive);
      });
    }
    result = segments.join('');
  }

  // Pass 1: EMAIL
  applyPass(EMAIL_REGEX, 'EMAIL');
  // Match labeled access codes before phone numbers and street addresses.
  applyPass(ACCESS_CODE_REGEX, 'CODE', { preservePrefix: true });
  if (seen.CODE.size > 0) {
    const codeValues = [...seen.CODE.keys()].join('|');
    const repeats = new RegExp(`(?<![A-Za-z0-9_-])(?:${codeValues})(?![A-Za-z0-9_-])`, 'g');
    applyPass(repeats, 'CODE');
  }
  // Pass 2: PHONE
  applyPass(PHONE_REGEX, 'PHONE');
  // Pass 3: ADDRESS
  applyPass(ADDRESS_REGEX, 'ADDRESS');
  // Pass 4: MONEY
  applyPass(MONEY_REGEX, 'MONEY');
  // Pass 5: HEALTH (case-insensitive)
  applyPass(HEALTH_REGEX, 'HEALTH', { caseInsensitive: true });
  // Pass 6a: PERSON (Title + Name)
  applyPass(PERSON_TITLE_REGEX, 'PERSON');
  // Pass 6b: PERSON (Capitalized First Last pairs excluding stopwords)
  {
    const segments = result.split(/(\[[A-Z]+_\d+\])/g);
    for (let i = 0; i < segments.length; i += 1) {
      if (PLACEHOLDER_TOKEN.test(segments[i])) continue;
      segments[i] = segments[i].replace(CAPITALIZED_RUN_REGEX, (run) => {
        const words = run.split(/\s+/);
        const out = [];
        let idx = 0;
        while (idx < words.length) {
          if (
            idx + 1 < words.length &&
            !PERSON_STOPWORDS.has(words[idx]) &&
            !PERSON_STOPWORDS.has(words[idx + 1])
          ) {
            const pair = `${words[idx]} ${words[idx + 1]}`;
            out.push(getPlaceholder('PERSON', pair, false));
            idx += 2;
          } else {
            out.push(words[idx]);
            idx += 1;
          }
        }
        return out.join(' ');
      });
    }
    result = segments.join('');
  }

  return { redacted: result, mapping, counts };
}

/**
 * Restore placeholders in a response string using the local mapping.
 * Unknown placeholders are left untouched.
 *
 * @param {string} text
 * @param {Record<string, string>} mapping
 * @returns {string}
 */
export function reinsert(text, mapping) {
  const input = String(text ?? '');
  if (!mapping || typeof mapping !== 'object') {
    return input;
  }
  return input.replace(/\[[A-Z]+_\d+\]/g, (token) =>
    Object.prototype.hasOwnProperty.call(mapping, token) ? mapping[token] : token
  );
}
