import test from 'node:test';
import assert from 'node:assert/strict';

import { renderMarkdown } from '../src/markdown.js';

test('renderMarkdown keeps <script> and HTML attributes escaped', () => {
  const html = renderMarkdown(
    'Hello <script>alert("xss")</script> & <img src="x" onerror="alert(1)">'
  );
  assert.ok(!html.includes('<script>'));
  assert.ok(!html.includes('<img'));
  assert.ok(
    html.includes(
      '&lt;script&gt;alert(&quot;xss&quot;)&lt;/script&gt; &amp; &lt;img src=&quot;x&quot; onerror=&quot;alert(1)&quot;&gt;'
    )
  );
});

test('renderMarkdown escapes HTML inside inline code and emphasis', () => {
  const html = renderMarkdown('Use `<script>bad()</script>` and **<b>bold</b>**');
  assert.equal(
    html,
    '<p>Use <code>&lt;script&gt;bad()&lt;/script&gt;</code> and <strong>&lt;b&gt;bold&lt;/b&gt;</strong></p>'
  );
});

test('renderMarkdown renders bold, italic, inline code, and headings', () => {
  const html = renderMarkdown(
    '## Meal Plan\n\nTry **lentil soup** with *warm bread* and `15 min` prep.'
  );
  assert.equal(
    html,
    '<h4>Meal Plan</h4><p>Try <strong>lentil soup</strong> with <em>warm bread</em> and <code>15 min</code> prep.</p>'
  );
});

test('renderMarkdown renders unordered bullets (* and -, including indented)', () => {
  const html = renderMarkdown('* **Oats** with berries\n- *Green* tea\n  * Honey');
  assert.equal(
    html,
    '<ul><li><strong>Oats</strong> with berries</li><li><em>Green</em> tea<ul><li>Honey</li></ul></li></ul>'
  );

  const topIndented = renderMarkdown('  * First item\n  - Second item');
  assert.equal(topIndented, '<ul><li>First item</li><li>Second item</li></ul>');
});

test('renderMarkdown renders numbered lists', () => {
  const html = renderMarkdown('1. Chop onions\n2. Simmer **20 minutes**\n3. Serve warm');
  assert.equal(
    html,
    '<ol><li>Chop onions</li><li>Simmer <strong>20 minutes</strong></li><li>Serve warm</li></ol>'
  );
});
