export function escapeHtml(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function formatInline(escapedText) {
  return escapedText
    .split(/(`[^`\n]+`)/g)
    .map((segment) => {
      if (segment.startsWith('`') && segment.endsWith('`') && segment.length >= 2) {
        return `<code>${segment.slice(1, -1)}</code>`;
      }
      return segment
        .replace(/\*\*\*(?!\s)(.+?)(?<!\s)\*\*\*/g, '<strong><em>$1</em></strong>')
        .replace(/\*\*(?!\s)(.+?)(?<!\s)\*\*/g, '<strong>$1</strong>')
        .replace(/(?<!\*)\*(?!\s)([^*\n]+?)(?<!\s)\*(?!\*)/g, '<em>$1</em>');
    })
    .join('');
}

export function renderMarkdown(text) {
  const escaped = escapeHtml(text).replace(/\r\n?/g, '\n');
  if (!escaped.trim()) {
    return '';
  }

  const lines = escaped.split('\n');
  const blocks = [];
  let paragraphLines = [];
  let listType = null;
  let listItems = [];
  let listBaseIndent = 0;

  function flushParagraph() {
    if (paragraphLines.length > 0) {
      blocks.push(`<p>${paragraphLines.join('<br>')}</p>`);
      paragraphLines = [];
    }
  }

  function flushList() {
    if (!listType || listItems.length === 0) {
      listType = null;
      listItems = [];
      return;
    }
    const inner = listItems
      .map((item) => {
        const sub =
          item.subItems.length > 0
            ? `<ul>${item.subItems.map((s) => `<li>${s}</li>`).join('')}</ul>`
            : '';
        return `<li>${item.html}${sub}</li>`;
      })
      .join('');
    blocks.push(`<${listType}>${inner}</${listType}>`);
    listType = null;
    listItems = [];
  }

  for (const rawLine of lines) {
    if (rawLine.trim() === '') {
      flushParagraph();
      flushList();
      continue;
    }

    const headingMatch = rawLine.match(/^\s*#{1,6}\s+(.+?)\s*$/);
    if (headingMatch) {
      flushParagraph();
      flushList();
      blocks.push(`<h4>${formatInline(headingMatch[1])}</h4>`);
      continue;
    }

    const bulletMatch = rawLine.match(/^([ \t]*)[*-]\s+(.+)$/);
    if (bulletMatch) {
      flushParagraph();
      const indent = bulletMatch[1].replace(/\t/g, '  ').length;
      const content = formatInline(bulletMatch[2]);
      if (listType !== 'ul') {
        flushList();
        listType = 'ul';
        listBaseIndent = indent;
      }
      if (indent >= listBaseIndent + 2 && listItems.length > 0) {
        listItems[listItems.length - 1].subItems.push(content);
      } else {
        if (indent < listBaseIndent) {
          listBaseIndent = indent;
        }
        listItems.push({ html: content, subItems: [] });
      }
      continue;
    }

    const numberedMatch = rawLine.match(/^[ \t]*\d+\.\s+(.+)$/);
    if (numberedMatch) {
      flushParagraph();
      if (listType !== 'ol') {
        flushList();
        listType = 'ol';
      }
      listItems.push({ html: formatInline(numberedMatch[1]), subItems: [] });
      continue;
    }

    flushList();
    paragraphLines.push(formatInline(rawLine));
  }

  flushParagraph();
  flushList();

  return blocks.join('');
}
