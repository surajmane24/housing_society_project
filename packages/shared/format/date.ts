const IST_OFFSET_MINUTES = 330; // India has no daylight saving: a fixed +05:30 is exact (ADR-004)
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

function toIst(iso: string): Date {
  const t = Date.parse(iso);
  if (Number.isNaN(t)) throw new RangeError(`Not a valid ISO date-time: "${iso}"`);
  // Shifted instant: read its UTC fields to get IST wall-clock fields.
  return new Date(t + IST_OFFSET_MINUTES * 60_000);
}

const two = (n: number) => String(n).padStart(2, '0');

/** "2026-12-10T07:00:00Z" -> "10-Dec-2026" (business time zone IST). */
export function formatDate(iso: string): string {
  const d = toIst(iso);
  return `${two(d.getUTCDate())}-${MONTHS[d.getUTCMonth()]}-${d.getUTCFullYear()}`;
}

/** "2026-12-10T07:00:00Z" -> "12:30 PM" (IST). */
export function formatTime(iso: string): string {
  const d = toIst(iso);
  const h = d.getUTCHours();
  const h12 = h % 12 === 0 ? 12 : h % 12;
  return `${h12}:${two(d.getUTCMinutes())} ${h < 12 ? 'AM' : 'PM'}`;
}

export function formatDateTime(iso: string): string {
  return `${formatDate(iso)}, ${formatTime(iso)}`;
}

/** The business date today in IST as `yyyy-mm-dd` (the server counts the same way, so "not in the future" agrees). */
export function todayIst(now: Date = new Date()): string {
  const d = new Date(now.getTime() + IST_OFFSET_MINUTES * 60_000);
  return `${d.getUTCFullYear()}-${two(d.getUTCMonth() + 1)}-${two(d.getUTCDate())}`;
}

/** "2026-12-10" -> "10-Dec-2026". A date without a time: it is not shifted by a time zone. */
export function formatDateOnly(date: string): string {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(date);
  if (!m) throw new RangeError(`Not a valid date: "${date}"`);
  return `${m[3]}-${MONTHS[Number(m[2]) - 1]}-${m[1]}`;
}

/**
 * The move-in of a link (design 6.1): the date, or "before <date of the link>" when the link was made by the upgrade (US-10) and the
 * real date is not known, or an empty text.
 */
export function formatMovedIn(
  link: { movedInOn?: string | null; movedInBefore?: string | null },
  beforeWord = 'before',
): string {
  if (link.movedInOn) return formatDateOnly(link.movedInOn);
  if (link.movedInBefore) return `${beforeWord} ${formatDateOnly(link.movedInBefore)}`;
  return '';
}
