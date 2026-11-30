/**
 * Shared smart-router implementation ported from shared/reference_router.py
 * and shared/routing-policy.json. Pure JS (no Firebase dependency).
 *
 * Also includes the deterministic regex/keyword classifier fallback used when
 * the on-device classifier model is unavailable (never calls cloud to classify).
 */

import { containsNumericAccessCode } from './redact.js';

export const DEFAULT_POLICY = {
  version: '1.0.0',
  routes: {
    local: {
      inference_mode: 'ONLY_ON_DEVICE',
      default_badge: 'On device',
    },
    hybrid: {
      inference_mode: 'PREFER_ON_DEVICE',
      default_badge: 'On device',
    },
    cloud: {
      inference_mode: 'PREFER_IN_CLOUD',
      default_badge: 'Cloud',
    },
    redact_then_cloud: {
      inference_mode: 'LOCAL_REDACT_THEN_CLOUD',
      default_badge: 'Redacted → Cloud',
    },
  },
  badges: {
    on_device: 'On device',
    cloud: 'Cloud',
    redacted_cloud: 'Redacted → Cloud',
    offline_fallback: 'Offline fallback',
  },
  rules: [
    {
      id: 'user_keep_on_device',
      description: "User toggled 'Keep on device' override; always stay on device.",
      when: {
        keepOnDevice: true,
      },
      route: 'local',
      badge: 'On device',
      reason: 'You selected Keep on device.',
    },
    {
      id: 'offline_fallback',
      description: 'Device is offline; run locally without network.',
      when: {
        online: false,
      },
      route: 'local',
      badge: 'Offline fallback',
      reason: 'Device is offline; running on device.',
    },
    {
      id: 'ondevice_unavailable_sensitive',
      description: 'No on-device model on this device; private request is redacted on device (regex) before falling back to cloud.',
      when: {
        onDeviceAvailable: false,
        'classifier.sensitive': true,
      },
      route: 'redact_then_cloud',
      badge: 'Redacted → Cloud',
      reason: 'No on-device model here; private details redacted before cloud.',
    },
    {
      id: 'ondevice_unavailable_cloud',
      description: 'No on-device model on this device; fall back to cloud by default.',
      when: {
        onDeviceAvailable: false,
      },
      route: 'cloud',
      badge: 'Cloud',
      reason: 'No on-device model on this device; using cloud.',
    },
    {
      id: 'sensitive_low_local',
      description: 'Private or sensitive request with low complexity stays strictly on device.',
      when: {
        'classifier.sensitive': true,
        'classifier.complexity': 'low',
      },
      route: 'local',
      badge: 'On device',
      reason: 'Contains private details and can be handled on device.',
    },
    {
      id: 'sensitive_high_redact_cloud',
      description:
        'Private or sensitive request with high complexity is redacted on device before calling cloud, then placeholders are restored locally.',
      when: {
        'classifier.sensitive': true,
        'classifier.complexity': 'high',
      },
      route: 'redact_then_cloud',
      badge: 'Redacted → Cloud',
      reason: 'Complex private request: redacted on device before cloud inference.',
    },
    {
      id: 'low_complexity_hybrid',
      description:
        'Non-sensitive, low-complexity request that does not need fresh world knowledge prefers on-device via hybrid mode.',
      when: {
        'classifier.complexity': 'low',
        'classifier.needs_world_knowledge': false,
      },
      route: 'hybrid',
      badge: 'On device',
      reason: 'Simple non-private request; prefers on-device model.',
    },
    {
      id: 'default_cloud',
      description:
        'All other non-sensitive requests (high complexity or needing world knowledge) run in cloud.',
      when: {},
      route: 'cloud',
      badge: 'Cloud',
      reason: 'Complex or world-knowledge request; running in cloud.',
    },
  ],
};

function lookup(data, dottedKey) {
  let current = data;
  for (const part of dottedKey.split('.')) {
    if (
      current === null ||
      current === undefined ||
      typeof current !== 'object' ||
      !(part in current)
    ) {
      return undefined;
    }
    current = current[part];
  }
  return current;
}

/**
 * Evaluate a routing request against the shared policy (first match wins).
 * Mirrors shared/reference_router.py:route_request exactly.
 *
 * @param {{ online: boolean, keepOnDevice: boolean, classifier: { sensitive: boolean, complexity: 'low'|'high', needs_world_knowledge: boolean } }} request
 * @param {object} [policy]
 * @returns {{ route: string, badge: string, rule_id: string, reason: string }}
 */
export function routeRequest(request, policy = DEFAULT_POLICY) {
  const activePolicy = policy ?? DEFAULT_POLICY;
  for (const rule of activePolicy.rules) {
    const conditions = rule.when ?? {};
    const matched = Object.entries(conditions).every(
      ([key, expected]) => lookup(request, key) === expected
    );
    if (matched) {
      return {
        route: rule.route,
        badge: rule.badge,
        rule_id: rule.id,
        reason: rule.reason,
      };
    }
  }
  throw new Error('Routing policy has no matching default rule');
}

// --- Local deterministic classifier fallback (never calls cloud) ---

const SENSITIVE_PATTERNS = [
  /\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b/, // email
  /(?:\+\d{1,3}[\s.-]?)?(?:\(\d{3}\)|\d{3})[\s.-]?\d{3}[\s.-]?\d{4}\b/, // phone
  /(?:\$|USD\s*)\d[\d,]*(?:\.\d{2})?|\b\d[\d,]*(?:\.\d{2})?\s*(?:dollars|USD)\b/i, // money
  /\b\d{1,5}\s+(?:[A-Z][a-zA-Z0-9]+\s+){1,3}(?:Street|St|Avenue|Ave|Road|Rd|Boulevard|Blvd|Drive|Dr|Lane|Ln|Court|Ct|Way|Terrace|Ter|Place|Pl)\.?\b/, // address
  /\b(?:asthma|diabetes|adhd|eczema|migraine|anxiety|depression|peanut allergy|shellfish allergy|gluten intolerance|lactose intolerance|high blood pressure|hypertension|albuterol|insulin|amoxicillin|ibuprofen|epipen|inhaler|zoloft|adderall|ritalin|metformin|lisinopril|prescription|biopsy|mri|therapy|doctor|pediatrician|medication|diagnosis|symptoms|ssn|social security|bank account|routing number|password|pin code|door code|alarm code|salary|mortgage|tuition|daycare bill|medical bill|privat(?:e|ely))\b/i,
  /\b(?:Dr|Mr|Mrs|Ms|Prof)\.?\s+[A-Z][a-z]+/,
  /\[(?:EMAIL|CODE|PHONE|ADDRESS|MONEY|HEALTH|PERSON)_\d+\]/,
];

const HIGH_COMPLEXITY_PATTERNS = [
  /\b(?:plan|itinerary|budget|compare|comparison|analyze|analysis|strategy|schedule for the week|5-day|7-day|weekly|monthly|detailed|step-by-step|comprehensive|meal plan|travel plan|pros and cons|optimize|research)\b/i,
];

const WORLD_KNOWLEDGE_PATTERNS = [
  /\b(?:weather|forecast|news|current|today's|latest|hours for|open now|directions to|flight|traffic|stock price|who won|what year|history of|capital of|best restaurants|near me|recipes? for|how far is|search the web|web search|look up online|(?:draft|send|write)\s+an?\s+(?:[\w,]+\s+){0,3}email)\b/i,
];

/**
 * Use the on-device classifier result when available, with a local check for numeric access codes.
 * @param {string} prompt
 * @param {{ sensitive: boolean, complexity: 'low'|'high', needs_world_knowledge: boolean }} [onDeviceResult]
 * @returns {{ sensitive: boolean, complexity: 'low'|'high', needs_world_knowledge: boolean }}
 */
export function classifyPromptFallback(prompt, onDeviceResult) {
  const text = String(prompt ?? '').trim();
  const containsCode = containsNumericAccessCode(text);
  if (onDeviceResult) {
    return { ...onDeviceResult, sensitive: onDeviceResult.sensitive || containsCode };
  }

  const sensitive = containsCode || SENSITIVE_PATTERNS.some((re) => re.test(text));
  const wordCount = text ? text.split(/\s+/).length : 0;
  const complexity =
    wordCount >= 24 || HIGH_COMPLEXITY_PATTERNS.some((re) => re.test(text))
      ? 'high'
      : 'low';
  const needs_world_knowledge = WORLD_KNOWLEDGE_PATTERNS.some((re) => re.test(text));

  return {
    sensitive,
    complexity,
    needs_world_knowledge,
  };
}
