import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { ChatMarkdown } from '../components/chat/ChatMarkdown';

describe('ChatMarkdown', () => {
  it('renders headings, bold text, inline code, italics, and lists', () => {
    const sample = [
      'Here is your overall spending summary for December 2026:',
      '',
      '* **Total Spent:** ₹22,079.50',
      '* **Total Transactions:** 7',
      '',
      '### Breakdown by Category:',
      '* **Rent:** ₹15,000.00 *(67.94%)* — `RENT`',
      '',
      '1. First step',
      '2. Second step',
    ].join('\n');

    const { container } = render(<ChatMarkdown content={sample} />);

    expect(screen.getByText('Breakdown by Category:').tagName).toBe('H5');
    expect(screen.getByText('Total Spent:').tagName).toBe('STRONG');
    expect(screen.getByText('RENT').tagName).toBe('CODE');
    expect(screen.getByText('(67.94%)').tagName).toBe('EM');
    expect(container.querySelectorAll('ul li')).toHaveLength(3);
    expect(container.querySelectorAll('ol li')).toHaveLength(2);
  });

  it('escapes raw HTML and scripts without injecting DOM nodes', () => {
    const xssPayload = 'Hello <script>alert("xss")</script> <img src="x" onerror="alert(1)" />';
    const { container } = render(<ChatMarkdown content={xssPayload} />);

    expect(container.querySelector('script')).toBeNull();
    expect(container.querySelector('img')).toBeNull();
    expect(container.textContent).toContain('<script>alert("xss")</script>');
    expect(container.textContent).toContain('<img src="x" onerror="alert(1)" />');
  });
});
