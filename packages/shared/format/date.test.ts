import { describe, expect, it } from 'vitest';
import { formatDate, formatDateOnly, formatDateTime, formatMovedIn, formatTime, todayIst } from './date';

describe('date and time in IST (AC-7.6)', () => {
  it('formats the Q7 examples', () => {
    expect(formatDate('2026-12-10T07:00:00Z')).toBe('10-Dec-2026');
    expect(formatTime('2026-12-10T07:00:00Z')).toBe('12:30 PM');
    expect(formatDateTime('2026-12-10T07:00:00Z')).toBe('10-Dec-2026, 12:30 PM');
  });
  it('23:59 UTC is already the next day in IST', () => {
    expect(formatDate('2026-12-10T23:59:00Z')).toBe('11-Dec-2026');
    expect(formatTime('2026-12-10T23:59:00Z')).toBe('5:29 AM');
  });
  it('handles midnight and noon', () => {
    expect(formatTime('2026-12-10T18:30:00Z')).toBe('12:00 AM');
    expect(formatTime('2026-12-10T06:30:00Z')).toBe('12:00 PM');
  });
  it('rolls over the year', () => {
    expect(formatDate('2026-12-31T20:00:00Z')).toBe('01-Jan-2027');
  });
  it('rejects garbage', () => {
    expect(() => formatDate('not a date')).toThrow(RangeError);
  });
});

describe('date-only helpers (F-003)', () => {
  it('todayIst follows the Indian date, not UTC', () => {
    expect(todayIst(new Date('2026-12-12T20:00:00Z'))).toBe('2026-12-13');
    expect(todayIst(new Date('2026-12-12T18:00:00Z'))).toBe('2026-12-12');
  });
  it('formatDateOnly does not shift the date', () => {
    expect(formatDateOnly('2026-12-10')).toBe('10-Dec-2026');
    expect(() => formatDateOnly('10/12/2026')).toThrow();
  });
  it('formatMovedIn shows the date, "before" a date, or nothing', () => {
    expect(formatMovedIn({ movedInOn: '2020-01-05' })).toBe('05-Jan-2020');
    expect(formatMovedIn({ movedInBefore: '2026-12-12' })).toBe('before 12-Dec-2026');
    expect(formatMovedIn({})).toBe('');
  });
});
