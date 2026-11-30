import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { resolve, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';

import { routeRequest, classifyPromptFallback, DEFAULT_POLICY } from '../src/router.js';

const __dirname = dirname(fileURLToPath(import.meta.url));
const sharedDir = resolve(__dirname, '../../shared');

const policy = JSON.parse(
  readFileSync(resolve(sharedDir, 'routing-policy.json'), 'utf8')
);
const { vectors } = JSON.parse(
  readFileSync(resolve(sharedDir, 'router-test-vectors.json'), 'utf8')
);

test('DEFAULT_POLICY rules match shared/routing-policy.json', () => {
  assert.deepEqual(DEFAULT_POLICY.rules, policy.rules);
});

for (const vec of vectors) {
  test(`router vector ${vec.id}: ${vec.description}`, () => {
    const decision = routeRequest(vec.input, policy);
    assert.equal(decision.route, vec.expected.route);
    assert.equal(decision.badge, vec.expected.badge);
    assert.equal(decision.rule_id, vec.expected.rule_id);
    assert.ok(decision.reason && decision.reason.length > 0);

    // Also verify default embedded policy matches identically
    const defaultDecision = routeRequest(vec.input);
    assert.deepEqual(defaultDecision, decision);
  });
}

test('classifyPromptFallback detects sensitive health/money prompts', () => {
  const res = classifyPromptFallback(
    'Plan a budget for Dr. Sarah Lin visit costing $320 for asthma therapy.'
  );
  assert.equal(res.sensitive, true);
  assert.equal(res.complexity, 'high');
});

test('labeled garage codes remain sensitive when the classifier misses them', () => {
  const prompt = 'Remember my garage code is 4821';
  const routeFor = (classifier) =>
    routeRequest({ online: true, keepOnDevice: false, classifier }).route;
  const onDeviceResult = { sensitive: false, complexity: 'low', needs_world_knowledge: false };

  assert.equal(routeFor(classifyPromptFallback(prompt)), 'local');
  assert.equal(routeFor(classifyPromptFallback(prompt, onDeviceResult)), 'local');
  assert.equal(
    routeFor(classifyPromptFallback(prompt, { ...onDeviceResult, complexity: 'high' })),
    'redact_then_cloud'
  );
});

test('classifyPromptFallback detects simple non-sensitive household prompt', () => {
  const res = classifyPromptFallback('Remind me to take out the trash at 7pm');
  assert.equal(res.sensitive, false);
  assert.equal(res.complexity, 'low');
  assert.equal(res.needs_world_knowledge, false);
});

test('classifyPromptFallback detects world knowledge prompt', () => {
  const res = classifyPromptFallback("What is today's weather forecast?");
  assert.equal(res.sensitive, false);
  assert.equal(res.needs_world_knowledge, true);
});
