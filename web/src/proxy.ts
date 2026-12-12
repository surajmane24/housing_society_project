import { NextResponse, type NextRequest } from 'next/server';
import { apiOriginOf, buildCsp } from '@/lib/csp';

/**
 * Runs before every page (`proxy.ts` is the Next 16 name for middleware). It makes a new nonce, sets the content
 * security policy on the request (so Next puts the nonce on its own scripts) and on the response (SEC-7).
 */
export function proxy(request: NextRequest) {
  const nonce = btoa(crypto.randomUUID());
  const csp = buildCsp({
    nonce,
    apiOrigin: apiOriginOf(process.env.NEXT_PUBLIC_API_BASE_URL ?? 'http://localhost:8080'),
    development: process.env.NODE_ENV === 'development',
  });
  const headers = new Headers(request.headers);
  headers.set('x-nonce', nonce);
  headers.set('Content-Security-Policy', csp);
  const response = NextResponse.next({ request: { headers } });
  response.headers.set('Content-Security-Policy', csp);
  return response;
}

export const config = {
  // Excluded: the folder `api/` (with the slash, so `/apix` and `/api-keys` keep the policy), the built files of
  // Next.js, the image route and the exact file `favicon.ico` (SEC-19)
  matcher: [{ source: '/((?!api/|_next/static/|_next/image$|favicon\\.ico$).*)' }],
};
