import { describe, expect, it } from 'vitest';
import { formatCategory, formatCurrency, formatYearMonthLabel } from '../utils/format';

describe('format utilities', () => {
  it('formats INR currency amounts and handles nullish values', () => {
    expect(formatCurrency(500, 'INR')).toContain('500.00');
    expect(formatCurrency(null, 'INR')).toBe('—');
    expect(formatCurrency(undefined, 'INR')).toBe('—');
  });

  it('formats expense categories and overall scope', () => {
    expect(formatCategory('PERSONAL_CARE')).toBe('Personal Care');
    expect(formatCategory('FOOD')).toBe('Food');
    expect(formatCategory(null)).toBe('Overall');
  });

  it('formats year-month label accurately', () => {
    expect(formatYearMonthLabel(2026, 12)).toBe('December 2026');
  });
});
