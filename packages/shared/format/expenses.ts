import { currentMonthIst, monthRange } from './month';

/** An expense is at most 365 days old when it is entered, and F-007 is of December 2026: no expense is ever older than this month. */
export const FIRST_EXPENSE_MONTH = '2025-12';

/** The months a person can choose for expenses, newest first; `also` is added when it is another one (a link to a month). */
export function expenseMonths(also = '', now: Date = new Date()): string[] {
  const months = monthRange(FIRST_EXPENSE_MONTH, currentMonthIst(now)).reverse();
  return also === '' || months.includes(also) ? months : [also, ...months].sort().reverse();
}
