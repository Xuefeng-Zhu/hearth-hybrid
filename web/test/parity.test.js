import test from 'node:test';
import assert from 'node:assert/strict';

import {
  organizeThreads,
  groupThreadSearchResults,
  normalizeTwoSentenceSummary,
} from '../src/threads.js';
import { validateApprovalArgs } from '../src/approvals.js';
import {
  groupMemoryByKind,
  filterReminders,
  filterInboxMessages,
  filterSkills,
  shouldFocusSearchOnSlash,
} from '../src/list-search.js';
import { clampGoalProgress, sanitizeFeedSections } from '../src/goals-feed.js';
import { normalizeFeedTopics } from '../src/settings.js';
import { SpriteClient } from '../src/api.js';

test('organizeThreads places Main first, then pinned side chats, then recent', () => {
  const org = organizeThreads([
    { id: 't2', title: 'Groceries', pinned: false, updated_at: '2026-11-29T10:00:00Z' },
    { id: 't3', title: 'Trip plan', pinned: true, updated_at: '2026-11-28T10:00:00Z' },
    { id: 't1', title: 'main', pinned: false, updated_at: '2026-11-27T10:00:00Z' },
  ]);
  assert.equal(org.main.id, 't1');
  assert.equal(org.main.title, 'Main');
  assert.deepEqual(
    org.all.map((t) => t.id),
    ['t1', 't3', 't2']
  );

  const emptyOrg = organizeThreads([]);
  assert.equal(emptyOrg.main.virtual, true);
  assert.equal(emptyOrg.main.title, 'Main');
});

test('groupThreadSearchResults groups hits by thread_id and normalizeTwoSentenceSummary caps at 2 sentences', () => {
  const groups = groupThreadSearchResults([
    { message_id: 'm1', thread_id: 't1', thread_title: 'Main', snippet: 'Soccer at 5' },
    { message_id: 'm2', thread_id: 't2', thread_title: 'Meals', snippet: 'Lentil soup' },
    { message_id: 'm3', thread_id: 't1', thread_title: 'Main', snippet: 'Bring cleats' },
  ]);
  assert.equal(groups.length, 2);
  assert.equal(groups[0].results.length, 2);
  assert.equal(
    normalizeTwoSentenceSummary('First sentence. Second sentence! Third sentence.'),
    'First sentence. Second sentence!'
  );
});

test('validateApprovalArgs validates create_reminder and save_memory proposals', () => {
  const okRem = validateApprovalArgs('create_reminder', {
    title: 'Soccer pickup',
    due_at: '2026-12-01T17:00:00Z',
    repeat: 'weekly',
  });
  assert.equal(okRem.ok, true);
  assert.equal(okRem.value.repeat, 'weekly');

  const badRem = validateApprovalArgs('create_reminder', { title: 'Test', due_at: 'not-a-date' });
  assert.equal(badRem.ok, false);

  const okMem = validateApprovalArgs('save_memory', {
    key: 'vet',
    value: 'Dr. Patel',
    kind: 'person',
  });
  assert.equal(okMem.ok, true);
  assert.equal(okMem.value.kind, 'person');
});

test('list-search filters, slash shortcut guard, and memory kind grouping', () => {
  assert.equal(
    filterReminders([{ title: 'Pack cleats' }, { title: 'Pay water bill' }], 'cleats').length,
    1
  );
  assert.equal(
    filterInboxMessages([{ subject: 'School newsletter', from: 'pta@school.org' }], 'pta').length,
    1
  );
  assert.equal(
    filterSkills([{ title: 'Meal prep', markdown: 'Plan 5 dinners' }], 'dinners').length,
    1
  );

  assert.equal(shouldFocusSearchOnSlash({ key: '/', target: { tagName: 'DIV' } }), true);
  assert.equal(shouldFocusSearchOnSlash({ key: '/', target: { tagName: 'INPUT' } }), false);

  const grouped = groupMemoryByKind([
    { key: 'mia', value: 'Age 8', kind: 'person' },
    { key: 'wifi', value: 'plum', kind: 'unknown' },
  ]);
  assert.equal(grouped.find((s) => s.kind === 'person').notes.length, 1);
  assert.equal(grouped.find((s) => s.kind === 'note').notes.length, 1);
});

test('goals-feed helpers clamp progress, sanitize feed URLs, and bound feedTopics', () => {
  assert.equal(clampGoalProgress(145), 100);
  assert.equal(clampGoalProgress(-10), 0);
  assert.equal(clampGoalProgress('35.4'), 35);

  const sections = sanitizeFeedSections([
    {
      topic: 'AI news',
      results: [
        { title: 'Good', url: 'https://example.com/news', snippet: 'Safe' },
        { title: 'Unsafe', url: 'javascript:alert(1)', snippet: 'Blocked' },
      ],
    },
  ]);
  assert.equal(sections[0].results.length, 1);
  assert.deepEqual(normalizeFeedTopics('one, two, three, four, five'), [
    'one',
    'two',
    'three',
    'four',
  ]);
});

test('SpriteClient replyInbox strictly requires confirmed:true', async () => {
  const client = new SpriteClient('http://sprite.local');
  await assert.rejects(
    () => client.replyInbox('msg_1', { text: 'Thanks!', confirmed: false }),
    /confirmation is required/i
  );
});
