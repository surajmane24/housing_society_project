import { expect, it } from 'vitest';
import { expenseMonths, expenseYears } from './expenses';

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

it('the financial years of these months, newest first (F-012 AC-10.3)', () => {
  expect(expenseYears(new Date('2026-12-26T06:00:00Z'))).toEqual(['2026-27', '2025-26']);
  expect(expenseYears(new Date('2027-03-31T18:31:00Z'))).toEqual(['2027-28', '2026-27', '2025-26']); // 1 April in India
});
