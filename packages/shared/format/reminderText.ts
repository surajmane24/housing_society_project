import { formatDateOnly, formatDateTime } from './date';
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

// ---- F-010 S-40: the reminder sent through HSP (web dialog and phone sheet use the same words) ----

/** What a channel will do for one person: `willSend`, or the reason it will not (`sendReminder.channelOff.<reason>`). */
export interface ReminderChannel {
  willSend?: boolean;
  reason?: string | null;
}

/** "push" when the channel will send, "push (no phone registered)" when not. */
export function reminderChannelText(
  t: Translate,
  name: 'inbox' | 'push' | 'email',
  will: ReminderChannel | undefined,
): string {
  const label: string = t(`sendReminder.channel.${name}`);
  if (will?.willSend) return label;
  return will?.reason ? `${label} (${t(`sendReminder.channelOff.${will.reason}`)})` : `${label} (—)`;
}

/** The part of the reminder preview that says why it cannot be sent now. */
export interface ReminderBlock {
  blockedReason?: string | null;
  lastReminder?: { at?: string } | null;
  nextAllowedAt?: string | null;
}

/** Why the reminder cannot be sent now, or null: "Last reminder sent <at>; you can send again after <next>" and the others. */
export function reminderBlockedText(t: Translate, p: ReminderBlock): string | null {
  if (!p.blockedReason) return null;
  if (p.blockedReason === 'REMINDED_RECENTLY') {
    return t('sendReminder.blocked.REMINDED_RECENTLY', {
      at: p.lastReminder?.at ? formatDateTime(p.lastReminder.at) : '',
      next: p.nextAllowedAt ? formatDateTime(p.nextAllowedAt) : '',
    });
  }
  return t(`sendReminder.blocked.${p.blockedReason}`);
}
