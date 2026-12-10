/**
 * The page to open after login (AC-2.3). Only a path of this site is accepted: it starts with one `/`, has no second
 * `/` or `\` after it (so `//evil.example` and `/\evil.example` are refused), and no control characters. Anything else
 * gives `/`, so a link cannot send a person to another site after login.
 */
export function safeReturnPath(next: string | null | undefined): string {
  if (!next || !next.startsWith('/') || next.startsWith('//') || next.includes('\\')) return '/';
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u001f\u007f]/.test(next)) return '/';
  if (/^\/(login|welcome)(\/|\?|#|$)/.test(next)) return '/';
  return next;
}
