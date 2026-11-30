/**
 * Sprite connector tool declarations, route/availability gating, and
 * Firebase AI Logic function-calling chat loop.
 *
 * Security & privacy invariants:
 * - Tools are ONLY declared on cloud-path routes ('cloud' and 'redact_then_cloud'),
 *   never on ONLY_ON_DEVICE / local or hybrid instances, and never when
 *   Keep-on-device is active or offline.
 * - Tool declarations are gated by cached /v1/tools availability.
 * - Unredacted private text is never passed to tools: tool arguments come
 *   strictly from the cloud model (which only ever sees redacted text).
 * - draft_email NEVER sends email; it returns { status: "awaiting_user_confirmation" }
 *   and surfaces a confirmation draft card for explicit user approval.
 */

import { Schema } from 'firebase/ai';
import { filterToolDeclarations, loadSettings } from './settings.js';

export const MAX_TOOL_ROUNDS = 3;

export const WEB_SEARCH_DECLARATION = {
  name: 'web_search',
  description:
    'Search the web for current information, local places, hours, weather, news, or links.',
  parameters: Schema.object({
    properties: {
      query: Schema.string({
        description: 'Concise search query string.',
      }),
      max_results: Schema.integer({
        description: 'Optional maximum number of search results to return (1 to 8).',
      }),
    },
    optionalProperties: ['max_results'],
  }),
};

export const DRAFT_EMAIL_DECLARATION = {
  name: 'draft_email',
  description:
    'Draft a plain-text email for the user to review and confirm in the app before sending. Does not send immediately.',
  parameters: Schema.object({
    properties: {
      to: Schema.string({
        description: 'Single recipient email address.',
      }),
      subject: Schema.string({
        description: 'Email subject line.',
      }),
      text: Schema.string({
        description: 'Plain-text email body.',
      }),
    },
  }),
};

export const CREATE_REMINDER_DECLARATION = {
  name: 'create_reminder',
  description:
    'Propose a household reminder for the user to review and approve in the app before scheduling. Never creates immediately.',
  parameters: Schema.object({
    properties: {
      title: Schema.string({
        description: 'Short reminder title.',
      }),
      due_at: Schema.string({
        description: 'ISO-8601 timestamp when the reminder is due (e.g. 2026-12-01T17:00:00Z).',
      }),
      repeat: Schema.string({
        description: 'Optional repeat schedule: none, daily, weekdays, weekly, or monthly.',
      }),
    },
    optionalProperties: ['repeat'],
  }),
};

export const SAVE_MEMORY_DECLARATION = {
  name: 'save_memory',
  description:
    'Propose saving a household memory note for the user to review and approve in the app before saving. Never saves immediately.',
  parameters: Schema.object({
    properties: {
      key: Schema.string({
        description: 'Short key for the memory note (e.g. dentist, wifi_guest).',
      }),
      value: Schema.string({
        description: 'Fact or note content to remember.',
      }),
      kind: Schema.string({
        description: 'Memory note kind: note, profile, person, place, topic, or daily.',
      }),
    },
  }),
};

/**
 * Check that a URL string is a safe http/https URL.
 *
 * @param {unknown} rawUrl
 * @returns {boolean}
 */
export function isSafeHttpUrl(rawUrl) {
  if (typeof rawUrl !== 'string' || !rawUrl.trim()) return false;
  try {
    const parsed = new URL(rawUrl);
    return parsed.protocol === 'http:' || parsed.protocol === 'https:';
  } catch {
    return false;
  }
}

/**
 * Determine which functionDeclarations (if any) may be exposed for a turn.
 *
 * @param {{
 *   route?: string,
 *   online?: boolean,
 *   keepOnDevice?: boolean,
 *   toolsStatus?: {
 *     web_search?: { available?: boolean, provider?: string | null },
 *     send_email?: { available?: boolean, requires_confirmation?: boolean },
 *   } | null,
 * }} [options]
 * @returns {Array<typeof WEB_SEARCH_DECLARATION | typeof DRAFT_EMAIL_DECLARATION>}
 */
export function getToolDeclarations(options = {}) {
  const { route, online = true, keepOnDevice = false, toolsStatus = null } = options;

  if (!online || keepOnDevice) {
    return [];
  }
  if (route !== 'cloud' && route !== 'redact_then_cloud') {
    return [];
  }
  if (!toolsStatus || typeof toolsStatus !== 'object') {
    return [];
  }

  const declarations = [];
  if (toolsStatus.web_search?.available === true) {
    declarations.push(WEB_SEARCH_DECLARATION);
  }
  if (toolsStatus.send_email?.available === true) {
    declarations.push(DRAFT_EMAIL_DECLARATION);
  }
  declarations.push(CREATE_REMINDER_DECLARATION, SAVE_MEMORY_DECLARATION);
  const activeSettings =
    options.settings ??
    (typeof options.showEmail === 'boolean' ? { showEmail: options.showEmail } : loadSettings());
  return filterToolDeclarations(declarations, activeSettings);
}

/**
 * Build the Firebase AI Logic `tools` array for `getGenerativeModel` / `startChat`,
 * or `undefined` when no tools are permitted or available.
 *
 * @param {Parameters<typeof getToolDeclarations>[0]} [options]
 * @returns {Array<{ functionDeclarations: Array<any> }> | undefined}
 */
export function buildCloudToolsConfig(options = {}) {
  const functionDeclarations = getToolDeclarations(options);
  return functionDeclarations.length > 0 ? [{ functionDeclarations }] : undefined;
}

/**
 * Dispatch a single model `functionCall` against the Sprite client.
 *
 * - `web_search`: calls Sprite `/v1/tools/web_search` and returns sanitized results.
 * - `draft_email`: NEVER calls `sendEmail`; returns `{ status: "awaiting_user_confirmation" }`
 *   and records a pending email draft for UI confirmation.
 *
 * @param {{ id?: string, name: string, args?: Record<string, any> }} call
 * @param {{ webSearch?: (payload: { query: string, max_results?: number }) => Promise<any>, sendEmail?: Function } | null | undefined} spriteClient
 * @returns {Promise<{
 *   functionResponse: { id?: string, name: string, response: Record<string, any> },
 *   toolUse:
 *     | { name: 'web_search', provider: string | null, query: string, results: Array<{ title: string, url: string, snippet: string, published: string | null }> }
 *     | { name: 'draft_email', to: string, subject: string, text: string, status: 'awaiting_user_confirmation' }
 *     | null,
 * }>}
 */
export async function dispatchFunctionCall(call, spriteClient) {
  const name = String(call?.name ?? '');
  const args = call?.args && typeof call.args === 'object' ? call.args : {};
  const idPatch = call?.id ? { id: call.id } : {};

  if (name === 'web_search') {
    const query = String(args.query ?? '').trim();
    if (!query) {
      return {
        functionResponse: {
          ...idPatch,
          name: 'web_search',
          response: { error: 'query is required.' },
        },
        toolUse: null,
      };
    }
    if (!spriteClient || typeof spriteClient.webSearch !== 'function') {
      return {
        functionResponse: {
          ...idPatch,
          name: 'web_search',
          response: { error: 'Web search connector is unavailable.' },
        },
        toolUse: null,
      };
    }

    const payload = { query };
    if (args.max_results !== undefined && args.max_results !== null) {
      const parsedMax = Number.parseInt(String(args.max_results), 10);
      if (!Number.isNaN(parsedMax)) {
        payload.max_results = parsedMax;
      }
    }

    try {
      const data = await spriteClient.webSearch(payload);
      const rawResults = Array.isArray(data?.results) ? data.results : [];
      const results = [];
      for (const item of rawResults) {
        if (!item || !isSafeHttpUrl(item.url)) continue;
        results.push({
          title: String(item.title || item.url),
          url: item.url,
          snippet: String(item.snippet ?? ''),
          published: item.published ?? null,
        });
      }
      const provider = data?.provider ? String(data.provider) : null;
      const resolvedQuery = data?.query ? String(data.query) : query;
      return {
        functionResponse: {
          ...idPatch,
          name: 'web_search',
          response: {
            provider,
            query: resolvedQuery,
            results,
          },
        },
        toolUse: {
          name: 'web_search',
          provider,
          query: resolvedQuery,
          results,
        },
      };
    } catch (err) {
      return {
        functionResponse: {
          ...idPatch,
          name: 'web_search',
          response: { error: err?.message || 'Web search failed.' },
        },
        toolUse: null,
      };
    }
  }

  if (name === 'draft_email') {
    const to = String(args.to ?? '').trim();
    const subject = String(args.subject ?? '').trim();
    const text = String(args.text ?? '').trim();
    const responseObj = { status: 'awaiting_user_confirmation' };

    return {
      functionResponse: {
        ...idPatch,
        name: 'draft_email',
        response: responseObj,
      },
      toolUse: {
        name: 'draft_email',
        to,
        subject,
        text,
        status: 'awaiting_user_confirmation',
      },
    };
  }

  if (name === 'create_reminder') {
    const title = String(args.title ?? '').trim();
    const due_at = String(args.due_at ?? '').trim();
    const rawRepeat = String(args.repeat ?? 'none').trim().toLowerCase();
    const repeat = rawRepeat || 'none';
    const responseObj = { status: 'awaiting_user_confirmation' };

    return {
      functionResponse: {
        ...idPatch,
        name: 'create_reminder',
        response: responseObj,
      },
      toolUse: {
        name: 'create_reminder',
        title,
        due_at,
        repeat,
        status: 'awaiting_user_confirmation',
      },
    };
  }

  if (name === 'save_memory') {
    const key = String(args.key ?? '').trim();
    const value = String(args.value ?? '').trim();
    const rawKind = String(args.kind ?? 'note').trim().toLowerCase();
    const kind = rawKind || 'note';
    const responseObj = { status: 'awaiting_user_confirmation' };

    return {
      functionResponse: {
        ...idPatch,
        name: 'save_memory',
        response: responseObj,
      },
      toolUse: {
        name: 'save_memory',
        key,
        value,
        kind,
        status: 'awaiting_user_confirmation',
      },
    };
  }

  return {
    functionResponse: {
      ...idPatch,
      name: name || 'unknown',
      response: { error: `Unknown tool: ${name || 'unknown'}` },
    },
    toolUse: null,
  };
}

/**
 * Execute a cloud-path prompt via Firebase AI Logic `startChat` / `sendMessage`,
 * resolving up to `maxRounds` (default 3) function-calling rounds.
 *
 * Falls back to `model.generateContent(input)` only if `startChat` is not
 * implemented on a minimal test double and no tools are configured.
 *
 * @param {{
 *   model: any,
 *   input: string,
 *   tools?: Array<{ functionDeclarations: Array<any> }>,
 *   spriteClient?: any,
 *   maxRounds?: number,
 * }} params
 */
export async function runChatWithTools({
  model,
  input,
  tools,
  spriteClient,
  maxRounds = MAX_TOOL_ROUNDS,
}) {
  if (typeof model?.startChat !== 'function') {
    const fallbackResult = await model.generateContent(input);
    const fallbackResponse = fallbackResult.response;
    return {
      response: fallbackResponse,
      text: fallbackResponse?.text?.() ?? '',
      toolUses: [],
      webSearches: [],
      emailDrafts: [],
      approvals: [],
      rounds: 0,
      extraTextChars: 0,
    };
  }

  const chat = model.startChat({ tools });
  let result = await chat.sendMessage(input);
  let rounds = 0;
  let extraTextChars = 0;
  const toolUses = [];

  while (rounds < maxRounds) {
    const calls = result?.response?.functionCalls?.();
    if (!Array.isArray(calls) || calls.length === 0) {
      break;
    }
    rounds += 1;
    const responseParts = [];
    for (const call of calls) {
      extraTextChars += JSON.stringify(call.args ?? {}).length;
      const { functionResponse, toolUse } = await dispatchFunctionCall(call, spriteClient);
      if (toolUse) {
        toolUses.push(toolUse);
      }
      extraTextChars += JSON.stringify(functionResponse.response ?? {}).length;
      responseParts.push({
        type: 'functionResponse',
        functionResponse,
      });
    }
    result = await chat.sendMessage(responseParts);
  }

  const finalResponse = result?.response;
  let text = finalResponse?.text?.() ?? '';
  const webSearches = toolUses.filter((u) => u.name === 'web_search');
  const emailDrafts = toolUses.filter((u) => u.name === 'draft_email');
  const approvals = toolUses.filter(
    (u) => u.name === 'create_reminder' || u.name === 'save_memory'
  );

  if (!text.trim() && emailDrafts.length > 0) {
    text = 'I prepared an email draft below. Review the details and click Send to deliver it.';
  } else if (!text.trim() && approvals.length > 0) {
    text = 'I prepared a proposal below. Review the details and click Approve to apply it.';
  }

  return {
    response: finalResponse,
    text,
    toolUses,
    webSearches,
    emailDrafts,
    approvals,
    rounds,
    extraTextChars,
  };
}
