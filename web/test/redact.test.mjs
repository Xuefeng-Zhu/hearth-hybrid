import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { resolve, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';

import { redact, reinsert } from '../src/redact.js';

const __dirname = dirname(fileURLToPath(import.meta.url));
const sharedDir = resolve(__dirname, '../../shared');

const { vectors } = JSON.parse(
  readFileSync(resolve(sharedDir, 'redaction-test-vectors.json'), 'utf8')
);

for (const vec of vectors) {
  test(`redaction vector ${vec.id}: ${vec.description}`, () => {
    const { redacted, mapping } = redact(vec.input);
    assert.equal(redacted, vec.expected_redacted);
    assert.deepEqual(mapping, vec.expected_mapping);

    // Round-trip reinsertion must restore original input
    const restored = reinsert(redacted, mapping);
    assert.equal(restored, vec.input);
  });
}

test('reinsert leaves unknown placeholders untouched', () => {
  const output = reinsert(
    'Hello [PERSON_1], your code is [UNKNOWN_9].',
    { '[PERSON_1]': 'Maya Chen' }
  );
  assert.equal(output, 'Hello Maya Chen, your code is [UNKNOWN_9].');
});
