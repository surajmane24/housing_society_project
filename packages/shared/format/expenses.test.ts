import { expect, it } from 'vitest';
import { expenseMonths } from './expenses';

const now = new Date('2026-12-31T19:00:00Z'); // 1 January 2027 in India

it('offers the months from December 2025 to this month in India, newest first (AC-3.5)', () => {
  const months = expenseMonths('', now);
  expect(months[0]).toBe('2027-01');
  expect(months.at(-1)).toBe('2025-12');
  expect(months).toHaveLength(14);
});
it('adds the month of a link in its place, once', () => {
  expect(expenseMonths('2024-05', now).at(-1)).toBe('2024-05');
  expect(expenseMonths('2026-05', now)).toHaveLength(14);
});
