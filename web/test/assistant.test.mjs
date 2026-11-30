import assert from 'node:assert/strict';
import test from 'node:test';

import { runAssistant } from '../src/assistant.js';
import { InferenceSource } from '../src/firebase.js';
import { createThreadsController } from '../src/threads.js';

const garagePrompt = 'Remember my garage code is 4821';
const publicPrompt = 'Plan a 3-day Seattle trip with a toddler';

function model(text, inferenceSource, inputs = []) {
  return {
    async generateContent(input) {
      inputs.push(input);
      return { response: { text: () => text, inferenceSource } };
    },
  };
}

test('classifier failure keeps a labeled garage code out of cloud-capable modes', async () => {
  const localInputs = [];
  const result = await runAssistant(garagePrompt, {
    online: true,
    models: {
      classifier: {
        async generateContent() {
          throw new Error('Simulated classifier failure');
        },
      },
      local: model('Saved locally.', InferenceSource.ON_DEVICE, localInputs),
    },
  });

  assert.equal(result.usedFallbackClassifier, true);
  assert.equal(result.routeDecision.rule_id, 'sensitive_low_local');
  assert.equal(result.actualSide, 'on_device');
  assert.deepEqual(localInputs, [garagePrompt]);
});

test('a missing device model or false-negative classification sends a placeholder only', async () => {
  const cases = [
    { onDeviceAvailable: false, rule: 'ondevice_unavailable_sensitive' },
    {
      onDeviceAvailable: true,
      classifier: model('{"sensitive":false,"complexity":"high","needs_world_knowledge":false}'),
      rule: 'sensitive_high_redact_cloud',
    },
  ];

  for (const { onDeviceAvailable, classifier, rule } of cases) {
    const cloudInputs = [];
    const result = await runAssistant(`${garagePrompt}. Include 4821.`, {
      online: true,
      onDeviceAvailable,
      models: {
        classifier,
        cloud: model('Your code is [CODE_1].', InferenceSource.IN_CLOUD, cloudInputs),
      },
    });
    assert.equal(result.routeDecision.rule_id, rule);
    assert.equal(result.actualSide, 'redacted_cloud');
    assert.equal(cloudInputs.length, 1);
    assert.match(cloudInputs[0], /garage code is \[CODE_1\]\. Include \[CODE_1\]\./);
    assert.ok(!cloudInputs[0].includes('4821'));
    assert.equal(result.text, 'Your code is 4821.');
  }
});

test('Sprite receives transcripts only from verified non-sensitive cloud turns', async (t) => {
  const originalDocument = globalThis.document;
  globalThis.document = {
    createElement: () => ({ setAttribute() {} }),
    body: { append() {} },
    addEventListener() {},
  };
  t.after(() => {
    if (originalDocument === undefined) delete globalThis.document;
    else globalThis.document = originalDocument;
  });

  const calls = [];
  const threads = createThreadsController({
    isSpriteOnline: () => true,
    spriteApi: {
      async createThread({ title }) {
        calls.push({ title });
        return { thread: { id: 'qa-thread', title } };
      },
      async addThreadMessage(id, { role, content }) {
        calls.push({ id, role, content });
      },
      async listThreads() {
        return [];
      },
    },
  });
  const local = model('A local reply.', InferenceSource.ON_DEVICE);
  const redactedCloud = model('Your code is [CODE_1].', InferenceSource.IN_CLOUD);
  const publicCloud = model('Here is a public trip plan.', InferenceSource.IN_CLOUD);

  const blocked = [
    [garagePrompt, { models: { local } }],
    [garagePrompt, { onDeviceAvailable: false, models: { cloud: redactedCloud } }],
    [publicPrompt, { keepOnDevice: true, models: { local } }],
    [publicPrompt, { online: false, models: { local } }],
    ['Pack cleats', { models: { hybrid: local } }],
    [publicPrompt, { models: { cloud: local } }],
    [publicPrompt, { models: { cloud: model('A reply with no SDK source.') } }],
  ];
  for (const [userText, options] of blocked) {
    const assistantRes = await runAssistant(userText, { online: true, ...options });
    await threads.recordTurn({ userText, assistantRes });
  }
  assert.deepEqual(calls, []);

  const assistantRes = await runAssistant(publicPrompt, {
    online: true,
    models: { cloud: publicCloud },
  });
  await threads.recordTurn({ userText: publicPrompt, assistantRes });
  assert.deepEqual(calls, [
    { title: 'Main' },
    { id: 'qa-thread', role: 'user', content: publicPrompt },
    { id: 'qa-thread', role: 'assistant', content: 'Here is a public trip plan.' },
  ]);
});
