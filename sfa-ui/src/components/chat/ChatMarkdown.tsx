import { Fragment, type ReactNode } from 'react';

interface ChatMarkdownProps {
  content: string;
}

const INLINE_PATTERN = /(\*\*[^*]+\*\*|`[^`]+`|\*[^*\n]+\*)/g;

function renderInline(text: string, keyPrefix: string): ReactNode[] {
  const tokens = text.split(INLINE_PATTERN);
  return tokens.map((token, index) => {
    const key = `${keyPrefix}-${index}`;
    if (token.startsWith('**') && token.endsWith('**') && token.length > 4) {
      return (
        <strong key={key} className="font-semibold text-slate-900 dark:text-white">
          {token.slice(2, -2)}
        </strong>
      );
    }
    if (token.startsWith('`') && token.endsWith('`') && token.length > 2) {
      return (
        <code
          key={key}
          className="rounded bg-slate-200/80 px-1 py-0.5 font-mono text-[0.85em] text-slate-900 dark:bg-slate-700 dark:text-slate-100"
        >
          {token.slice(1, -1)}
        </code>
      );
    }
    if (token.startsWith('*') && token.endsWith('*') && token.length > 2) {
      return (
        <em key={key} className="italic">
          {token.slice(1, -1)}
        </em>
      );
    }
    return <Fragment key={key}>{token}</Fragment>;
  });
}

/**
 * Pure React JSX Markdown renderer for assistant replies.
 * Never uses dangerouslySetInnerHTML so raw HTML / scripts remain escaped text.
 */
export function ChatMarkdown({ content }: ChatMarkdownProps) {
  const lines = content.replace(/\r\n/g, '\n').split('\n');
  const blocks: ReactNode[] = [];
  let i = 0;

  while (i < lines.length) {
    const trimmed = lines[i].trim();

    if (!trimmed) {
      i++;
      continue;
    }

    const headingMatch = /^(#{1,3})\s+(.+)$/.exec(trimmed);
    if (headingMatch) {
      const level = headingMatch[1].length;
      const text = headingMatch[2];
      const key = `h-${i}`;
      if (level === 1) {
        blocks.push(
          <h3 key={key} className="text-base font-bold text-slate-900 dark:text-white">
            {renderInline(text, key)}
          </h3>
        );
      } else if (level === 2) {
        blocks.push(
          <h4 key={key} className="text-sm font-bold text-slate-900 dark:text-white">
            {renderInline(text, key)}
          </h4>
        );
      } else {
        blocks.push(
          <h5 key={key} className="text-sm font-semibold text-slate-900 dark:text-white">
            {renderInline(text, key)}
          </h5>
        );
      }
      i++;
      continue;
    }

    if (/^[-*]\s+/.test(trimmed)) {
      const items: string[] = [];
      const startIndex = i;
      while (i < lines.length && /^[-*]\s+/.test(lines[i].trim())) {
        items.push(lines[i].trim().replace(/^[-*]\s+/, ''));
        i++;
      }
      blocks.push(
        <ul key={`ul-${startIndex}`} className="list-disc space-y-1 pl-5">
          {items.map((item, idx) => (
            <li key={`li-${startIndex}-${idx}`}>{renderInline(item, `li-${startIndex}-${idx}`)}</li>
          ))}
        </ul>
      );
      continue;
    }

    if (/^\d+\.\s+/.test(trimmed)) {
      const items: string[] = [];
      const startIndex = i;
      while (i < lines.length && /^\d+\.\s+/.test(lines[i].trim())) {
        items.push(lines[i].trim().replace(/^\d+\.\s+/, ''));
        i++;
      }
      blocks.push(
        <ol key={`ol-${startIndex}`} className="list-decimal space-y-1 pl-5">
          {items.map((item, idx) => (
            <li key={`oli-${startIndex}-${idx}`}>{renderInline(item, `oli-${startIndex}-${idx}`)}</li>
          ))}
        </ol>
      );
      continue;
    }

    const paragraphLines: string[] = [];
    const startIndex = i;
    while (
      i < lines.length &&
      lines[i].trim() !== '' &&
      !/^(#{1,3})\s+/.test(lines[i].trim()) &&
      !/^[-*]\s+/.test(lines[i].trim()) &&
      !/^\d+\.\s+/.test(lines[i].trim())
    ) {
      paragraphLines.push(lines[i].trim());
      i++;
    }
    blocks.push(
      <p key={`p-${startIndex}`} className="leading-relaxed">
        {paragraphLines.map((line, idx) => (
          <Fragment key={`pl-${startIndex}-${idx}`}>
            {idx > 0 && <br />}
            {renderInline(line, `pl-${startIndex}-${idx}`)}
          </Fragment>
        ))}
      </p>
    );
  }

  return <div className="space-y-2 break-words">{blocks}</div>;
}
