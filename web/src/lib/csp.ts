/**
 * The content security policy of every page (SEC-7, AC-8.1, design 6.2). Scripts need the nonce of the request;
 * `'unsafe-inline'` is for styles only, because Radix sets inline styles. Development adds what hot reload needs.
 */
export function buildCsp(options: { nonce: string; apiOrigin: string; development: boolean }): string {
  const { nonce, apiOrigin, development } = options;
  const script = ["'self'", `'nonce-${nonce}'`, "'strict-dynamic'", ...(development ? ["'unsafe-eval'"] : [])];
  const connect = ["'self'", apiOrigin, ...(development ? ['ws:', 'wss:'] : [])];
  return [
    "default-src 'self'",
    `script-src ${script.join(' ')}`,
    "style-src 'self' 'unsafe-inline'",
    "img-src 'self' data:",
    "font-src 'self'",
    `connect-src ${connect.join(' ')}`,
    "object-src 'none'",
    "base-uri 'none'",
    "form-action 'self'",
    "frame-ancestors 'none'",
  ].join('; ');
}

/** The origin (scheme, host, port) of the API address, so `connect-src` allows exactly that and nothing wider. */
export function apiOriginOf(apiBaseUrl: string): string {
  try {
    return new URL(apiBaseUrl).origin;
  } catch {
    return "'none'";
  }
}
