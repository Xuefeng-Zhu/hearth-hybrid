import test from 'node:test';
import assert from 'node:assert/strict';

import {
  DEFAULT_WEATHER_LOCATION,
  wmoCodeToText,
  wmoCodeToIcon,
  formatRepeatLabel,
  getUpcomingReminders,
  inferArtifactKind,
  inferArtifactTitle,
  canSaveReplyAsArtifact,
  formatRelativeTime,
  buildRedactedEmailPrompt,
} from '../src/hearth-helpers.js';
import { reinsert } from '../src/redact.js';
import { SpriteClient } from '../src/api.js';
import {
  isSafeHttpUrl,
  getToolDeclarations,
  dispatchFunctionCall,
} from '../src/tools.js';

test('DEFAULT_WEATHER_LOCATION provides fallback coordinates 47.68, -122.15', () => {
  assert.equal(DEFAULT_WEATHER_LOCATION.lat, 47.68);
  assert.equal(DEFAULT_WEATHER_LOCATION.lon, -122.15);
});

test('wmoCodeToText maps Open-Meteo WMO codes and handles invalid inputs', () => {
  assert.equal(wmoCodeToText(0), 'Clear sky');
  assert.equal(wmoCodeToText(2), 'Partly cloudy');
  assert.equal(wmoCodeToText(45), 'Foggy');
  assert.equal(wmoCodeToText(61), 'Light rain');
  assert.equal(wmoCodeToText(73), 'Snow');
  assert.equal(wmoCodeToText(80), 'Light rain showers');
  assert.equal(wmoCodeToText(95), 'Thunderstorm');
  assert.equal(wmoCodeToText(60), 'Rain');
  assert.equal(wmoCodeToText(null), 'Unknown');
  assert.equal(wmoCodeToText(''), 'Unknown');
  assert.equal(wmoCodeToText('not-a-number'), 'Unknown');
});

test('wmoCodeToIcon maps WMO codes to Hearth stroke icon names', () => {
  assert.equal(wmoCodeToIcon(0), 'sun');
  assert.equal(wmoCodeToIcon(1), 'sun');
  assert.equal(wmoCodeToIcon(3), 'cloud');
  assert.equal(wmoCodeToIcon(61), 'cloud-rain');
  assert.equal(wmoCodeToIcon(81), 'cloud-rain');
  assert.equal(wmoCodeToIcon(73), 'snowflake');
  assert.equal(wmoCodeToIcon(85), 'snowflake');
  assert.equal(wmoCodeToIcon(95), 'zap');
  assert.equal(wmoCodeToIcon(undefined), 'cloud');
});

test('formatRepeatLabel returns empty string for none and readable labels for schedules', () => {
  assert.equal(formatRepeatLabel('none'), '');
  assert.equal(formatRepeatLabel('NONE'), '');
  assert.equal(formatRepeatLabel(''), '');
  assert.equal(formatRepeatLabel(null), '');
  assert.equal(formatRepeatLabel('daily'), 'Daily');
  assert.equal(formatRepeatLabel('weekdays'), 'Weekdays');
  assert.equal(formatRepeatLabel('weekly'), 'Weekly');
  assert.equal(formatRepeatLabel('monthly'), 'Monthly');
});

test('Today shows only future scheduled reminders', () => {
  const now = new Date('2026-11-29T22:00:00Z');
  const reminders = [
    { id: 'past', status: 'scheduled', due_at: '2026-11-29T21:00:00Z' },
    { id: 'due-now', status: 'scheduled', due_at: '2026-11-29T22:00:00Z' },
    { id: 'cancelled', status: 'cancelled', due_at: '2026-11-29T23:00:00Z' },
    { id: 'fired', status: 'fired', due_at: '2026-11-30T00:00:00Z' },
    { id: 'upcoming', status: 'scheduled', due_at: '2026-11-30T01:00:00Z' },
    { id: 'invalid-date', status: 'scheduled', due_at: '' },
  ];

  assert.deepEqual(getUpcomingReminders(reminders, now), [reminders[4]]);
  assert.equal(reminders.length, 6);
});

test('inferArtifactKind detects markdown lists as plan and prose as note', () => {
  assert.equal(inferArtifactKind('## Dinner Plan\n- Lentil soup\n- Pasta'), 'plan');
  assert.equal(inferArtifactKind('1. Preheat oven\n2. Bake 20 min'), 'plan');
  assert.equal(inferArtifactKind('A calm reminder about Saturday afternoon.'), 'note');
  assert.equal(inferArtifactKind(''), 'note');
});

test('inferArtifactTitle cleans markdown syntax and caps length at 200 chars', () => {
  assert.equal(
    inferArtifactTitle('\n\n## **5-Day Vegetarian Dinner Plan**\n- Monday: Tacos'),
    '5-Day Vegetarian Dinner Plan'
  );
  assert.equal(inferArtifactTitle('- `Quick` grocery note'), 'Quick grocery note');
  assert.equal(inferArtifactTitle('   \n  '), 'Saved note');
  const longLine = `# ${'A'.repeat(250)}`;
  assert.equal(inferArtifactTitle(longLine).length, 200);
});

test('canSaveReplyAsArtifact enforces the never-save-private rule', () => {
  assert.equal(canSaveReplyAsArtifact('cloud'), true);
  assert.equal(canSaveReplyAsArtifact('hybrid'), true);
  assert.equal(canSaveReplyAsArtifact('local'), false);
  assert.equal(canSaveReplyAsArtifact('private'), false);
  assert.equal(canSaveReplyAsArtifact('redact_then_cloud'), false);
  assert.equal(canSaveReplyAsArtifact('offline_fallback'), false);

  assert.equal(
    canSaveReplyAsArtifact({
      text: 'Here is a 5-day vegetarian dinner plan.',
      routeDecision: { route: 'cloud', rule_id: 'world_or_high_cloud' },
      actualSide: 'cloud',
      classifier: { sensitive: false },
    }),
    true
  );

  assert.equal(
    canSaveReplyAsArtifact({
      text: 'Stored alarm code locally.',
      routeDecision: { route: 'local', rule_id: 'user_keep_on_device' },
      actualSide: 'on_device',
    }),
    false
  );

  assert.equal(
    canSaveReplyAsArtifact({
      text: 'Redacted health budget plan.',
      routeDecision: { route: 'redact_then_cloud', rule_id: 'sensitive_high_redact_cloud' },
      actualSide: 'redacted_cloud',
      classifier: { sensitive: true },
    }),
    false
  );

  assert.equal(
    canSaveReplyAsArtifact({
      text: '   ',
      routeDecision: { route: 'cloud' },
      actualSide: 'cloud',
    }),
    false
  );
});

test('formatRelativeTime formats concise relative timestamps', () => {
  const now = new Date('2026-11-29T22:00:00Z');
  assert.equal(formatRelativeTime('2026-11-29T21:59:40Z', now), 'Just now');
  assert.equal(formatRelativeTime('2026-11-29T21:45:00Z', now), '15m ago');
  assert.equal(formatRelativeTime('2026-11-29T19:00:00Z', now), '3h ago');
  assert.equal(formatRelativeTime('2026-11-28T22:00:00Z', now), 'Yesterday');
  assert.equal(formatRelativeTime('2026-11-26T22:00:00Z', now), '3d ago');
  assert.equal(formatRelativeTime('', now), '');
});

test('buildRedactedEmailPrompt redacts PII before constructing the assistant prompt', () => {
  const { prompt, mapping } = buildRedactedEmailPrompt({
    from: 'Dr. Sarah Lin <sarah.lin@clinic.org>',
    subject: 'Invoice $320 for visit',
    text: 'Please call 415-555-0123 regarding 1205 Oak Ave.',
  });

  assert.ok(prompt.startsWith('Summarize and plan any next steps for this private email:'));
  assert.ok(!prompt.includes('sarah.lin@clinic.org'));
  assert.ok(!prompt.includes('415-555-0123'));
  assert.ok(!prompt.includes('$320'));
  assert.ok(Object.keys(mapping).length >= 3);

  const restored = reinsert(prompt, mapping);
  assert.ok(restored.includes('sarah.lin@clinic.org'));
  assert.ok(restored.includes('415-555-0123'));
  assert.ok(restored.includes('$320'));

  const previewFallback = buildRedactedEmailPrompt({
    preview: 'Call 415-555-0199 soon.',
  });
  assert.ok(previewFallback.prompt.includes('Subject: (No subject)'));
  assert.ok(!previewFallback.prompt.includes('415-555-0199'));
});

test('SpriteClient sends X-Hearth-Key on POST /v1/devices and re-registers once on 401', async () => {
  const calls = [];
  const origFetch = globalThis.fetch;
  const origStorage = globalThis.localStorage;

  const store = new Map([
    [
      'hearth_hybrid_sprite_device_v1',
      JSON.stringify({ device_id: 'dev_old', token: 'stale_tok' }),
    ],
  ]);

  globalThis.localStorage = {
    getItem: (k) => store.get(k) ?? null,
    setItem: (k, v) => store.set(k, String(v)),
    removeItem: (k) => store.delete(k),
  };

  let memoryAttempts = 0;
  globalThis.fetch = async (url, init = {}) => {
    calls.push({ url, method: init.method, headers: init.headers });
    if (url.endsWith('/v1/memory')) {
      memoryAttempts += 1;
      if (memoryAttempts === 1) {
        return new Response(JSON.stringify({ error: 'Unauthorized' }), { status: 401 });
      }
      return new Response(JSON.stringify({ notes: [{ key: 'wifi', value: 'plum' }] }), {
        status: 200,
      });
    }
    if (url.endsWith('/v1/devices')) {
      return new Response(
        JSON.stringify({
          device_id: 'dev_fresh',
          token: 'fresh_tok',
          platform: 'web',
          created_at: '2026-11-29T22:00:00Z',
        }),
        { status: 201 }
      );
    }
    return new Response('{}', { status: 200 });
  };

  try {
    const client = new SpriteClient('http://sprite.local', { hearthKey: 'secret-reg-key' });
    const notes = await client.listMemory();
    assert.equal(notes.length, 1);
    assert.equal(calls.length, 3);
    assert.equal(calls[0].headers.Authorization, 'Bearer stale_tok');
    assert.equal(calls[1].url, 'http://sprite.local/v1/devices');
    assert.equal(calls[1].headers['X-Hearth-Key'], 'secret-reg-key');
    assert.equal(calls[2].headers.Authorization, 'Bearer fresh_tok');
  } finally {
    globalThis.fetch = origFetch;
    globalThis.localStorage = origStorage;
  }
});

test('SpriteClient sendEmail requires confirmed:true and surfaces 403 status', async () => {
  const origFetch = globalThis.fetch;
  const origStorage = globalThis.localStorage;
  globalThis.localStorage = {
    getItem: () => JSON.stringify({ device_id: 'dev_1', token: 'tok_1' }),
    setItem: () => {},
    removeItem: () => {},
  };
  globalThis.fetch = async () =>
    new Response(JSON.stringify({ error: 'Mail tools are disabled on this server.' }), {
      status: 403,
    });

  try {
    const client = new SpriteClient('http://sprite.local');
    await assert.rejects(
      () => client.sendEmail({ to: 'a@b.com', subject: 'Hi', text: 'Body', confirmed: false }),
      /confirmation is required/i
    );
    await assert.rejects(
      () => client.sendEmail({ to: 'a@b.com', subject: 'Hi', text: 'Body', confirmed: true }),
      (err) => err.status === 403
    );
  } finally {
    globalThis.fetch = origFetch;
    globalThis.localStorage = origStorage;
  }
});

test('tools helpers gate declarations, sanitize links, and never auto-send draft_email', async () => {
  assert.equal(isSafeHttpUrl('https://exa.ai/search'), true);
  assert.equal(isSafeHttpUrl('http://localhost:8080/item'), true);
  assert.equal(isSafeHttpUrl('javascript:alert(1)'), false);
  assert.equal(isSafeHttpUrl('data:text/html,hi'), false);

  const toolsStatus = {
    web_search: { available: true, provider: 'exa' },
    send_email: { available: true, requires_confirmation: true },
  };
  assert.equal(getToolDeclarations({ route: 'local', online: true, toolsStatus }).length, 0);
  assert.equal(
    getToolDeclarations({ route: 'cloud', online: true, keepOnDevice: true, toolsStatus }).length,
    0
  );
  assert.deepEqual(
    getToolDeclarations({ route: 'cloud', online: true, toolsStatus }).map((d) => d.name),
    ['web_search', 'draft_email', 'create_reminder', 'save_memory']
  );

  let sendEmailCalled = false;
  let createReminderCalled = false;
  let putMemoryCalled = false;
  const fakeSprite = {
    sendEmail: async () => {
      sendEmailCalled = true;
    },
    createReminder: async () => {
      createReminderCalled = true;
    },
    putMemory: async () => {
      putMemoryCalled = true;
    },
    webSearch: async ({ query }) => ({
      provider: 'exa',
      query,
      results: [
        { title: 'Safe 1', url: 'https://example.com/1', snippet: 'One' },
        { title: 'Bad', url: 'javascript:evil()', snippet: 'Skip' },
      ],
    }),
  };

  const draftRes = await dispatchFunctionCall(
    { name: 'draft_email', args: { to: 'friend@example.com', subject: 'Dinner', text: '6pm?' } },
    fakeSprite
  );
  assert.equal(sendEmailCalled, false);
  assert.equal(draftRes.functionResponse.response.status, 'awaiting_user_confirmation');
  assert.equal(draftRes.toolUse.status, 'awaiting_user_confirmation');

  const remRes = await dispatchFunctionCall(
    { name: 'create_reminder', args: { title: 'Pick up milk', due_at: '2026-12-01T17:00:00Z' } },
    fakeSprite
  );
  assert.equal(createReminderCalled, false);
  assert.equal(remRes.functionResponse.response.status, 'awaiting_user_confirmation');
  assert.equal(remRes.toolUse.status, 'awaiting_user_confirmation');

  const memRes = await dispatchFunctionCall(
    { name: 'save_memory', args: { key: 'dentist', value: 'Dr. Chen', kind: 'person' } },
    fakeSprite
  );
  assert.equal(putMemoryCalled, false);
  assert.equal(memRes.functionResponse.response.status, 'awaiting_user_confirmation');
  assert.equal(memRes.toolUse.status, 'awaiting_user_confirmation');

  const searchRes = await dispatchFunctionCall(
    { name: 'web_search', args: { query: 'parks near me' } },
    fakeSprite
  );
  assert.equal(searchRes.toolUse.provider, 'exa');
  assert.equal(searchRes.toolUse.results.length, 1);
  assert.equal(searchRes.toolUse.results[0].url, 'https://example.com/1');
});
