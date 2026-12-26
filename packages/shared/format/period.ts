import { addMonths, currentMonthIst, monthRange } from './month';

/** The period of a figure or a report, as `ReportPeriod` of the backend: `2026-12`, or the financial year `2026-27` (April to March). */
export interface Period {
  kind: 'MONTH' | 'FINANCIAL_YEAR';
  value: string;
}

/** How many months can be chosen: the current one and the 59 before it (F-012 AC-3.7). The server refuses any other. */
const MONTHS = 60;

/** The financial year a month lies in: "2027-03" gives "2026-27", "2027-04" gives "2027-28". */
export function financialYearOf(month: string): string {
  const [year, m] = month.split('-').map(Number) as [number, number];
  const first = m >= 4 ? year : year - 1;
  return `${first}-${String((first + 1) % 100).padStart(2, '0')}`;
}

/** The months a person can choose for a figure, newest first, by the calendar of India. */
export function selectableMonths(now: Date = new Date()): string[] {
  const last = currentMonthIst(now);
  return monthRange(addMonths(last, 1 - MONTHS), last).reverse();
}

/** The financial years with at least one of these months, newest first (RF-5). */
export function selectableFinancialYears(now: Date = new Date()): string[] {
  return [...new Set(selectableMonths(now).map(financialYearOf))];
}

/** The first and the last day of a period, both included: what the filters of the lists need. */
export function periodDays({ kind, value }: Period): { from: string; to: string } {
  const year = Number(value.slice(0, 4));
  if (kind === 'FINANCIAL_YEAR') return { from: `${year}-04-01`, to: `${year + 1}-03-31` };
  const lastDay = new Date(Date.UTC(year, Number(value.slice(5, 7)), 0)).getUTCDate();
  return { from: `${value}-01`, to: `${value}-${lastDay}` };
}
