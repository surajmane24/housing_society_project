import { formatDate, formatTime } from './date';

const IST_OFFSET_MS = 330 * 60_000;
const istDay = (t: number) => new Date(t + IST_OFFSET_MS).toISOString().slice(0, 10);

/** The time of an Inbox item: the time today (India time), otherwise the date ("10-Dec-2026"). */
export function formatInboxTime(iso: string, now: Date = new Date()): string {
  const t = Date.parse(iso);
  if (Number.isNaN(t)) throw new RangeError(`Not a valid ISO date-time: "${iso}"`);
  return istDay(t) === istDay(now.getTime()) ? formatTime(iso) : formatDate(iso);
}

/** AC-4.2: the number on the bell and the home screen; nothing for none, "99+" above 99. */
export function formatUnreadCount(count: number | undefined | null): string {
  if (!count || count <= 0) return '';
  return count > 99 ? '99+' : String(count);
}

/** What an Inbox item is about, as the server sends it. */
export interface NotificationSourceRef {
  kind: string;
  id: string;
  available: boolean;
}

/**
 * AC-4.6: the page "Open" leads to, the same route on web and phone; null when the Source is no longer available or has no page.
 * A feature with a new Source kind adds its route here (recipe 2.3 step 3).
 */
export function notificationTarget(source: NotificationSourceRef | null | undefined): string | null {
  if (!source || !source.available) return null;
  switch (source.kind) {
    case 'BILL':
      return `/my-bills/${source.id}`;
    case 'PAYMENT':
      return `/my-payments/${source.id}`;
    case 'FLAT_DUES':
      return '/my-dues';
    case 'BILL_RUN':
      return '/bills';
    case 'EXPENSE':
      return `/expenses/${source.id}`;
    case 'NOTICE':
      return `/notices/${source.id}`;
    case 'COMPLAINT':
      return `/complaints/${source.id}`;
    // the weekly summary; the id is the society
    case 'COMPLAINT_LIST':
      return '/complaints?pastTarget=true';
    default:
      return null;
  }
}
