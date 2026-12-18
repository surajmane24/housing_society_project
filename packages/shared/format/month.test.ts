import { describe, expect, it } from 'vitest';
import { addMonths, currentMonthIst, formatMonth } from './month';

describe('month helpers', () => {
  it('formats a month with its name', () => {
    expect(formatMonth('2026-12')).toBe('December 2026');
    expect(formatMonth('2027-01')).toBe('January 2027');
  });
  it('refuses text that is not a month', () => {
    expect(() => formatMonth('2026-13')).toThrow(RangeError);
    expect(() => formatMonth('2026-1')).toThrow(RangeError);
  });
  it('adds months across a year end', () => {
    expect(addMonths('2026-11', 3)).toBe('2027-02');
    expect(addMonths('2026-01', -1)).toBe('2025-12');
    expect(addMonths('2026-05', 0)).toBe('2026-05');
  });
  it('takes the month of India, also when UTC is still in the old month', () => {
    expect(currentMonthIst(new Date('2026-11-30T20:00:00Z'))).toBe('2026-12');
    expect(currentMonthIst(new Date('2026-12-15T10:00:00Z'))).toBe('2026-12');
  });
});
