import { formatDateOnly } from './date';
import { formatInr } from './money';

/** The part of the flat account the reminder needs (F-005 US-17). */
export interface ReminderAccount {
  societyName?: string;
  flatLabel?: string;
  totalDues?: string;
  overdueAmount?: string;
  oldestDueDate?: string;
}

type Translate = (...args: any[]) => any; // eslint-disable-line @typescript-eslint/no-explicit-any

const isPositive = (v: string | undefined): boolean =>
  v !== undefined && /[1-9]/.test(v.replace(/\.0*$/, '').replace(/\./, ''));

/**
 * The text a committee person copies or shares to remind a flat (AC-17.1, 17.2): society, flat, total dues, the overdue amount (only above 0)
 * and the oldest due date. It has no resident name, no mobile number and no link, and HSP sends nothing. `t` is `i18n.getFixedT(language)`.
 */
export function buildReminderText(t: Translate, account: ReminderAccount): string {
  const lines = [
    t('reminder.line1', {
      society: account.societyName ?? '',
      flat: account.flatLabel ?? '',
      total: formatInr(account.totalDues ?? '0'),
    }),
  ];
  if (isPositive(account.overdueAmount)) {
    lines.push(t('reminder.overdue', { overdue: formatInr(account.overdueAmount ?? '0') }));
  }
  if (account.oldestDueDate) {
    lines.push(t('reminder.oldest', { date: formatDateOnly(account.oldestDueDate) }));
  }
  lines.push(t('reminder.closing'));
  return lines.join('\n');
}
