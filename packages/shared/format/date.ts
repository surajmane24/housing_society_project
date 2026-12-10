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
