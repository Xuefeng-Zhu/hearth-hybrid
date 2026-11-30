/**
 * Ember assistant orchestration:
 * 1. Classify prompt on-device (ONLY_ON_DEVICE) -> fallback to local regex classifier (never cloud).
 * 2. Route via shared routing policy (src/router.js).
 * 3. Execute on chosen Firebase AI Logic model (local / hybrid / cloud / redact_then_cloud).
 * 4. Report the inference source returned by Firebase AI Logic.
 */

import { routeRequest, classifyPromptFallback } from './router.js';
import { redact, reinsert } from './redact.js';
import { getFirebaseContext, InferenceSource } from './firebase.js';
import { buildCloudToolsConfig, runChatWithTools } from './tools.js';

function estimateTokens(text) {
  if (!text) return 0;
  return Math.max(1, Math.ceil(String(text).length / 4));
}

function parseClassifierJson(rawText) {
  if (!rawText) return null;
  const match = String(rawText).match(/\{[\s\S]*\}/);
  if (!match) return null;
  try {
    const parsed = JSON.parse(match[0]);
    if (
      typeof parsed.sensitive === 'boolean' &&
      (parsed.complexity === 'low' || parsed.complexity === 'high') &&
      typeof parsed.needs_world_knowledge === 'boolean'
    ) {
      return parsed;
    }
  } catch {
    return null;
  }
  return null;
}

const PRE_REDACTED_RE = /\[(?:EMAIL|CODE|PHONE|ADDRESS|MONEY|HEALTH|PERSON)_\d+\]/;

/**
 * Classify a prompt strictly on-device, falling back to deterministic regex/keywords.
 * Never calls a cloud model for classification.
 */
export async function classifyPrompt(prompt, classifierModel) {
  const hasPlaceholders = PRE_REDACTED_RE.test(String(prompt ?? ''));
  if (classifierModel) {
    try {
      const res = await classifierModel.generateContent(prompt);
      const text = res?.response?.text?.() ?? '';
      const parsed = parseClassifierJson(text);
      if (parsed) {
        if (hasPlaceholders) parsed.sensitive = true;
        return {
          classifier: classifyPromptFallback(prompt, parsed),
          usedFallbackClassifier: false,
        };
      }
    } catch {
      // On-device classifier unavailable; fall back to local regex/keyword classifier.
    }
  }
  const fallback = classifyPromptFallback(prompt);
  if (hasPlaceholders) fallback.sensitive = true;
  return {
    classifier: fallback,
    usedFallbackClassifier: true,
  };
}

function detectRanOn(response) {
  const source = response?.inferenceSource;
  if (source === InferenceSource.ON_DEVICE) {
    return 'device';
  }
  if (source === InferenceSource.IN_CLOUD) {
    return 'cloud';
  }
  throw new Error('Firebase AI Logic did not report where this response ran.');
}

function buildContextPrefix(contextNotes, includePrivate) {
  if (!Array.isArray(contextNotes) || contextNotes.length === 0) return '';
  const allowed = contextNotes.filter((n) => includePrivate || !n.private);
  if (allowed.length === 0) return '';
  const lines = allowed.slice(0, 8).map((n) => `- ${n.key}: ${n.value}`);
  return `Household notes for context:\n${lines.join('\n')}\n\nUser request:\n`;
}

/**
 * Run a user message through Hearth's smart hybrid router and chosen model.
 *
 * @param {string} prompt
 * @param {{
 *   keepOnDevice?: boolean,
 *   online?: boolean,
 *   contextNotes?: Array<{ key: string, value: string, private?: boolean }>,
 *   models?: { classifier?: any, local?: any, hybrid?: any, cloud?: any },
 *   apiClient?: any,
 * }} [options]
 * @returns {Promise<{
 *   text: string,
 *   routeDecision: { route: string, badge: string, rule_id: string, reason: string },
 *   ranOn: 'device' | 'cloud',
 *   cloudExecutionConfirmed: boolean,
 *   actualSide: 'on_device' | 'cloud' | 'redacted_cloud' | 'offline_fallback',
 *   badge: string,
 *   latencyMs: number,
 *   classifier: { sensitive: boolean, complexity: 'low'|'high', needs_world_knowledge: boolean },
 *   usedFallbackClassifier: boolean,
 *   redactedPrompt: string | null,
 *   redactionMapping: Record<string, string> | null,
 *   tokensLocal: number,
 *   tokensCloud: number,
 * }>}
 */
export async function runAssistant(prompt, options = {}) {
  const startedAt = typeof performance !== 'undefined' ? performance.now() : Date.now();
  const online =
    typeof options.online === 'boolean'
      ? options.online
      : typeof navigator !== 'undefined'
        ? navigator.onLine
        : true;
  const keepOnDevice = Boolean(options.keepOnDevice);
  const contextNotes = options.contextNotes ?? [];

  const fbCtx = options.models ? { configured: true, models: options.models } : getFirebaseContext();
  const models = fbCtx.models;

  // 1. Classify strictly on-device (or local regex fallback)
  const { classifier, usedFallbackClassifier } = await classifyPrompt(
    prompt,
    models?.classifier
  );
  if (Object.keys(options.initialRedactionMapping ?? {}).length > 0) {
    classifier.sensitive = true;
  }

  // 2. Evaluate shared routing policy
  const routeDecision = routeRequest({
    online,
    keepOnDevice,
    // Default true: only an explicit "no on-device model" probe falls back to cloud.
    onDeviceAvailable: options.onDeviceAvailable !== false,
    classifier,
  });

  if (!models) {
    throw new Error(
      'Firebase is not configured yet. Copy web/.env.example to web/.env.local and add your VITE_FIREBASE_* settings.'
    );
  }

  let text = '';
  let ranOn;
  let redactedPrompt = null;
  let redactionMapping = null;
  let tokensLocal = 0;
  let tokensCloud = 0;
  let toolUses = [];
  let webSearches = [];
  let emailDrafts = [];
  let approvals = [];
  let toolRounds = 0;

  async function resolveCloudTools() {
    if (!online || keepOnDevice) return undefined;
    let activeToolsStatus = options.toolsStatus ?? options.apiClient?.toolsStatus ?? null;
    if (!activeToolsStatus && typeof options.apiClient?.getToolsStatus === 'function') {
      try {
        activeToolsStatus = await options.apiClient.getToolsStatus();
      } catch {
        activeToolsStatus = null;
      }
    }
    return buildCloudToolsConfig({
      route: routeDecision.route,
      online,
      keepOnDevice,
      toolsStatus: activeToolsStatus,
    });
  }

  // 3. Execute on the chosen model
  if (routeDecision.route === 'local') {
    if (!models.local) {
      throw new Error('On-device AI is unavailable in this browser. This request stayed on your device.');
    }
    const fullPrompt = buildContextPrefix(contextNotes, true) + prompt;
    const result = await models.local.generateContent(fullPrompt);
    const response = result.response;
    ranOn = detectRanOn(response);
    if (ranOn !== 'device') {
      throw new Error('Firebase AI Logic reported a cloud response for a device-only request.');
    }
    text = response.text();
    tokensLocal = estimateTokens(fullPrompt) + estimateTokens(text);
  } else if (routeDecision.route === 'hybrid') {
    const fullPrompt = buildContextPrefix(contextNotes, false) + prompt;
    const result = await models.hybrid.generateContent(fullPrompt);
    const response = result.response;
    text = response.text();
    ranOn = detectRanOn(response);
    if (ranOn === 'device') {
      tokensLocal = estimateTokens(fullPrompt) + estimateTokens(text);
    } else {
      tokensCloud = estimateTokens(fullPrompt) + estimateTokens(text);
    }
  } else if (routeDecision.route === 'redact_then_cloud') {
    // Redact strictly on device before any cloud call
    const redaction = redact(prompt);
    redactedPrompt = redaction.redacted;
    redactionMapping = {
      ...(options.initialRedactionMapping || {}),
      ...redaction.mapping,
    };
    tokensLocal += estimateTokens(prompt);

    const cloudInput =
      buildContextPrefix(contextNotes, false) +
      redactedPrompt +
      '\n\n(Important: keep any [CATEGORY_N] placeholders unchanged in your reply.)';

    const tools = await resolveCloudTools();
    const chatRes = await runChatWithTools({
      model: models.cloud,
      input: cloudInput,
      tools,
      spriteClient: tools ? options.apiClient : null,
    });
    const rawReply = chatRes.text;
    ranOn = detectRanOn(chatRes.response);
    toolUses = chatRes.toolUses;
    webSearches = chatRes.webSearches;
    emailDrafts = (chatRes.emailDrafts || []).map((draft) => ({
      ...draft,
      to: reinsert(draft.to, redactionMapping),
      subject: reinsert(draft.subject, redactionMapping),
      text: reinsert(draft.text, redactionMapping),
    }));
    approvals = (chatRes.approvals || []).map((item) => {
      if (item.name === 'create_reminder') {
        return {
          ...item,
          title: reinsert(item.title, redactionMapping),
          due_at: reinsert(item.due_at, redactionMapping),
        };
      }
      if (item.name === 'save_memory') {
        return {
          ...item,
          key: reinsert(item.key, redactionMapping),
          value: reinsert(item.value, redactionMapping),
        };
      }
      return item;
    });
    toolRounds = chatRes.rounds;

    // Restore placeholders locally on device for user-facing reply text only
    text = reinsert(rawReply, redactionMapping);

    const extraTokens = Math.ceil((chatRes.extraTextChars || 0) / 4);
    if (ranOn === 'cloud') {
      tokensCloud = estimateTokens(cloudInput) + estimateTokens(rawReply) + extraTokens;
    } else {
      tokensLocal += estimateTokens(cloudInput) + estimateTokens(rawReply) + extraTokens;
    }
  } else {
    // 'cloud' (PREFER_IN_CLOUD)
    const fullPrompt = buildContextPrefix(contextNotes, false) + prompt;
    const tools = await resolveCloudTools();
    const chatRes = await runChatWithTools({
      model: models.cloud,
      input: fullPrompt,
      tools,
      spriteClient: tools ? options.apiClient : null,
    });
    text = chatRes.text;
    ranOn = detectRanOn(chatRes.response);
    toolUses = chatRes.toolUses;
    webSearches = chatRes.webSearches;
    emailDrafts = chatRes.emailDrafts;
    approvals = chatRes.approvals || [];
    toolRounds = chatRes.rounds;

    const extraTokens = Math.ceil((chatRes.extraTextChars || 0) / 4);
    if (ranOn === 'cloud') {
      tokensCloud = estimateTokens(fullPrompt) + estimateTokens(text) + extraTokens;
    } else {
      tokensLocal = estimateTokens(fullPrompt) + estimateTokens(text) + extraTokens;
    }
  }

  // 4. Compute real badge & telemetry side based on actual execution
  let actualSide;
  let badge;
  if (routeDecision.rule_id === 'offline_fallback') {
    actualSide = 'offline_fallback';
    badge = 'Offline fallback';
  } else if (routeDecision.route === 'redact_then_cloud') {
    if (ranOn === 'cloud') {
      actualSide = 'redacted_cloud';
      badge = 'Redacted → Cloud';
    } else {
      actualSide = 'on_device';
      badge = 'On device';
    }
  } else if (ranOn === 'device') {
    actualSide = 'on_device';
    badge = 'On device';
  } else {
    actualSide = 'cloud';
    badge = 'Cloud';
  }

  const endedAt = typeof performance !== 'undefined' ? performance.now() : Date.now();
  const latencyMs = Math.max(1, Math.round(endedAt - startedAt));

  // 5. Best-effort anonymous route telemetry to Sprite (non-blocking)
  if (options.apiClient && online) {
    options.apiClient
      .postRouteLog({
        platform: 'web',
        intended_route: routeDecision.route,
        actual_side: actualSide,
        tokens_local: tokensLocal,
        tokens_cloud: tokensCloud,
        latency_ms: latencyMs,
      })
      .catch(() => {});
  }

  return {
    text,
    routeDecision,
    ranOn,
    cloudExecutionConfirmed: ranOn === 'cloud',
    actualSide,
    badge,
    latencyMs,
    classifier,
    usedFallbackClassifier,
    redactedPrompt,
    redactionMapping,
    tokensLocal,
    tokensCloud,
    toolUses,
    webSearches,
    emailDrafts,
    approvals,
    toolRounds,
  };
}
