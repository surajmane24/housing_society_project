/**
 * The page to open after login (AC-2.3). Only a path of this site is accepted: it starts with one `/`, has no second
 * `/` or `\` after it (so `//evil.example` and `/\evil.example` are refused), no control characters, and it stays on this
 * site after the dot segments are resolved (`/..//evil.example`, `/.//evil.example`). Anything else
 * gives `/`, so a link cannot send a person to another site after login.
 */
export function safeReturnPath(next: string | null | undefined): string {
  if (!next || !next.startsWith('/') || next.startsWith('//') || next.includes('\\')) return '/';
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u001f\u007f]/.test(next)) return '/';
  if (/^\/(login|welcome)(\/|\?|#|$)/.test(next)) return '/';
  // Resolve it like a browser does (SEC-19): `/..//evil.example` and `/.//evil.example` become `//evil.example`,
  // which would leave the site. Only a path of this site, not starting with `//`, and not login or welcome, is kept.
  try {
    const base = 'http://hsp.invalid';
    const resolved = new URL(next, base);
    if (resolved.origin !== base || resolved.pathname.startsWith('//')) return '/';
    if (/^\/(login|welcome)(\/|$)/.test(resolved.pathname)) return '/';
  } catch {
    return '/';
  }
  return next;
}
