/**
 * Firebase, App Check, and Firebase AI Logic hybrid model initialization.
 *
 * Uses exact Firebase JS SDK 13.x hybrid API:
 * - getAI(app, { backend: new GoogleAIBackend() })
 * - getGenerativeModel(ai, { mode: InferenceMode.*, inCloudParams, onDeviceParams })
 * - App Check via ReCaptchaEnterpriseProvider + debug token in dev
 */

import { initializeApp, getApps, getApp } from 'firebase/app';
import {
  initializeAppCheck,
  ReCaptchaEnterpriseProvider,
  getToken as getAppCheckTokenResult,
} from 'firebase/app-check';
import {
  getAI,
  getGenerativeModel,
  GoogleAIBackend,
  InferenceMode,
  InferenceSource,
} from 'firebase/ai';

import { DEFAULT_POLICY } from './router.js';
import { buildCloudToolsConfig } from './tools.js';

export { InferenceMode, InferenceSource };

export const DEFAULT_CLOUD_MODEL =
  import.meta.env?.VITE_CLOUD_MODEL || 'gemini-3.8-flash';

const CLASSIFIER_SYSTEM_PROMPT = [
  'You are a strict JSON privacy and complexity classifier for a household assistant.',
  'Classify the user message and reply ONLY with compact JSON matching:',
  '{"sensitive": boolean, "complexity": "low"|"high", "needs_world_knowledge": boolean}',
  'Mark sensitive=true for personal names, health/medical info, money/bills, addresses, phones, emails, or codes.',
  'Mark complexity="high" for multi-day planning, budgets, comparisons, or detailed itineraries.',
  'Mark needs_world_knowledge=true for current facts, weather, hours, news, web search, drafting/sending email, or external lookup.',
].join(' ');

const EMBER_SYSTEM_PROMPT = [
  'You are Ember, a warm, concise, practical household helper for a busy parent.',
  'Give clear, actionable answers for notes, reminders, family schedules, and household planning.',
  'If the prompt contains privacy placeholders like [PERSON_1], [HEALTH_1], [MONEY_1], [ADDRESS_1], [PHONE_1], or [EMAIL_1],',
  'keep those exact placeholder tokens intact in your response so the device can restore them locally.',
].join(' ');

const CLOUD_SYSTEM_PROMPT = [
  EMBER_SYSTEM_PROMPT,
  'When web_search is available, use it for live facts, local places, hours, weather, news, or links.',
  'When draft_email is available and the user asks to write or send an email to a recipient, call draft_email so the user can review and confirm sending in the app.',
  'When create_reminder is available and the user asks to schedule a reminder, call create_reminder with an ISO-8601 due_at timestamp so the user can approve it.',
  'When save_memory is available and the user asks to save a non-private household note, call save_memory with an appropriate kind (note, profile, person, place, topic, or daily) so the user can approve it.',
].join(' ');

function getEnv(key) {
  return import.meta.env?.[key] || '';
}

export function getFirebaseConfig() {
  return {
    apiKey: getEnv('VITE_FIREBASE_API_KEY'),
    authDomain: getEnv('VITE_FIREBASE_AUTH_DOMAIN'),
    projectId: getEnv('VITE_FIREBASE_PROJECT_ID'),
    storageBucket: getEnv('VITE_FIREBASE_STORAGE_BUCKET'),
    messagingSenderId: getEnv('VITE_FIREBASE_MESSAGING_SENDER_ID'),
    appId: getEnv('VITE_FIREBASE_APP_ID'),
  };
}

export function isFirebaseConfigured() {
  const cfg = getFirebaseConfig();
  return Boolean(
    cfg.apiKey &&
      cfg.projectId &&
      cfg.appId &&
      !cfg.apiKey.startsWith('your-') &&
      !cfg.projectId.startsWith('your-')
  );
}

/**
 * Map policy inference_mode string (from shared/routing-policy.json) to SDK InferenceMode.
 */
function resolveMode(routeKey, fallbackMode) {
  const policyMode = DEFAULT_POLICY.routes?.[routeKey]?.inference_mode;
  if (policyMode && policyMode in InferenceMode) {
    return InferenceMode[policyMode];
  }
  return fallbackMode;
}

let cachedContext = null;

/**
 * Initialize Firebase App, App Check, AI Logic, and the 4 hybrid model instances:
 * classifier (ONLY_ON_DEVICE), local (ONLY_ON_DEVICE), hybrid (PREFER_ON_DEVICE), cloud (PREFER_IN_CLOUD).
 */
export function getFirebaseContext() {
  if (cachedContext) return cachedContext;

  if (!isFirebaseConfigured()) {
    cachedContext = {
      configured: false,
      app: null,
      appCheck: null,
      ai: null,
      models: null,
      cloudModelName: DEFAULT_CLOUD_MODEL,
      appCheckMode: 'unconfigured',
    };
    return cachedContext;
  }

  const config = getFirebaseConfig();
  const app = getApps().length > 0 ? getApp() : initializeApp(config);

  // App Check initialization (debug token in dev or when VITE_APPCHECK_DEBUG_TOKEN is set)
  let appCheck = null;
  let appCheckMode = 'disabled';
  const debugTokenEnv = getEnv('VITE_APPCHECK_DEBUG_TOKEN');
  const siteKey = getEnv('VITE_APPCHECK_RECAPTCHA_SITE_KEY');
  const isDev = Boolean(import.meta.env?.DEV);

  if (typeof self !== 'undefined' && (isDev || debugTokenEnv)) {
    // Firebase App Check debug provider reads self.FIREBASE_APPCHECK_DEBUG_TOKEN
    // before initializeAppCheck() is called.
    self.FIREBASE_APPCHECK_DEBUG_TOKEN =
      debugTokenEnv && debugTokenEnv !== 'true' ? debugTokenEnv : true;
    appCheckMode = 'debug';
  }

  if (siteKey || appCheckMode === 'debug') {
    try {
      appCheck = initializeAppCheck(app, {
        provider: new ReCaptchaEnterpriseProvider(
          siteKey || 'debug-mode-placeholder-site-key'
        ),
        isTokenAutoRefreshEnabled: true,
      });
      if (appCheckMode !== 'debug') {
        appCheckMode = 'recaptcha-enterprise';
      }
    } catch (err) {
      console.warn('[Hearth] App Check initialization failed:', err);
    }
  }

  const ai = getAI(app, { backend: new GoogleAIBackend() });

  const cloudModelName = DEFAULT_CLOUD_MODEL;

  const models = {
    classifier: getGenerativeModel(ai, {
      mode: InferenceMode.ONLY_ON_DEVICE,
      onDeviceParams: {
        createOptions: {
          initialPrompts: [{ role: 'system', content: CLASSIFIER_SYSTEM_PROMPT }],
        },
      },
    }),
    local: getGenerativeModel(ai, {
      mode: resolveMode('local', InferenceMode.ONLY_ON_DEVICE),
      onDeviceParams: {
        createOptions: {
          initialPrompts: [{ role: 'system', content: EMBER_SYSTEM_PROMPT }],
        },
      },
    }),
    hybrid: getGenerativeModel(ai, {
      mode: resolveMode('hybrid', InferenceMode.PREFER_ON_DEVICE),
      inCloudParams: {
        model: cloudModelName,
        systemInstruction: EMBER_SYSTEM_PROMPT,
      },
      onDeviceParams: {
        createOptions: {
          initialPrompts: [{ role: 'system', content: EMBER_SYSTEM_PROMPT }],
        },
      },
    }),
    cloud: getGenerativeModel(ai, {
      mode: resolveMode('cloud', InferenceMode.PREFER_IN_CLOUD),
      inCloudParams: {
        model: cloudModelName,
        systemInstruction: CLOUD_SYSTEM_PROMPT,
      },
      onDeviceParams: {
        createOptions: {
          initialPrompts: [{ role: 'system', content: EMBER_SYSTEM_PROMPT }],
        },
      },
    }),
  };

  cachedContext = {
    configured: true,
    app,
    appCheck,
    ai,
    models,
    cloudModelName,
    appCheckMode,
  };
  return cachedContext;
}

/**
 * Sync cached /v1/tools connector availability onto ONLY the PREFER_IN_CLOUD
 * model instance (`models.cloud`). Local/classifier/hybrid instances never receive tools.
 */
export function syncCloudModelTools(toolsStatus, { online = true, keepOnDevice = false } = {}) {
  const ctx = getFirebaseContext();
  if (!ctx?.models?.cloud) return;
  ctx.models.cloud.tools = buildCloudToolsConfig({
    route: 'cloud',
    online,
    keepOnDevice,
    toolsStatus,
  });
}

/**
 * Retrieve a fresh or cached App Check token string (for forwarding to Sprite).
 * Returns null if App Check is not initialized or token retrieval fails.
 */
export async function getAppCheckToken() {
  const ctx = getFirebaseContext();
  if (!ctx.appCheck) return null;
  try {
    const result = await getAppCheckTokenResult(ctx.appCheck, false);
    return result?.token || null;
  } catch {
    return null;
  }
}

/**
 * Probe Chrome Built-in AI (Prompt API / Gemma 4 for Built-in AI) availability.
 *
 * @returns {Promise<{ available: boolean, status: string, hint: string }>}
 */
export async function checkOnDeviceAvailability() {
  const flagHint =
    'Enable chrome://flags → "Gemma 4 for Built-in AI" (Chrome desktop ≥139) and restart Chrome.';

  try {
    // Modern Chrome Prompt API (LanguageModel global)
    if (typeof globalThis.LanguageModel?.availability === 'function') {
      const status = await globalThis.LanguageModel.availability();
      if (status === 'available' || status === 'readily') {
        return {
          available: true,
          status: 'available',
          hint: 'Chrome built-in on-device AI is ready.',
        };
      }
      if (status === 'downloadable' || status === 'downloading' || status === 'after-download') {
        return {
          available: false,
          status,
          hint: `On-device model status: ${status}. Keep Chrome open to finish downloading.`,
        };
      }
      return {
        available: false,
        status: String(status),
        hint: flagHint,
      };
    }

    // Legacy window.ai.languageModel.capabilities fallback
    if (typeof globalThis.ai?.languageModel?.capabilities === 'function') {
      const caps = await globalThis.ai.languageModel.capabilities();
      const status = caps?.available || 'no';
      return {
        available: status === 'readily',
        status,
        hint: status === 'readily' ? 'Chrome built-in on-device AI is ready.' : flagHint,
      };
    }
  } catch (err) {
    return {
      available: false,
      status: 'error',
      hint: `${flagHint} (${err?.message || 'probe failed'})`,
    };
  }

  return {
    available: false,
    status: 'unavailable',
    hint: flagHint,
  };
}
