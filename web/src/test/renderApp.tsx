import { ApiError, createHspClient } from '@hsp/shared/api';
import { createSession, type Session, type TokenResult } from '@hsp/shared/auth';
import { render } from '@testing-library/react';
import type { ReactElement } from 'react';
import { vi } from 'vitest';
import { Providers } from '@/app/providers';

export { nav, router } from './navigation';

export const ME = {
  memberId: '00000000-0000-4000-8000-000000000001',
  personId: '00000000-0000-4000-8000-000000000002',
  name: 'Asha Patil',
  mobile: '+919000000101',
  email: 'asha@example.com',
  language: 'en',
  society: { id: '00000000-0000-4000-8000-000000000003', name: 'Green Meadows Society' },
  flatLabels: [] as string[],
  roles: ['SOCIETY_ADMIN'],
  permissions: ['PROFILE_OWN', 'SESSION_OWN', 'PEOPLE_VIEW'],
  status: 'ACTIVE',
  emailConfirmed: false,
  webAppUrl: 'http://localhost:3000',
  version: 3,
};

export const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });
export const problem = (status: number, code: string, extra: Record<string, unknown> = {}) =>
  json({ status, code, title: code, type: 'urn:test', ...extra }, status);

type Handler = (request: Request) => Response | Promise<Response>;

/** A fake server: `routes['POST /api/v1/auth/otp']`. Unknown calls answer 404 so a test sees what it forgot. */
export function fakeServer(routes: Record<string, Handler>) {
  const calls: { key: string; body: unknown }[] = [];
  const fetch = vi.fn(async (request: Request) => {
    const key = `${request.method} ${new URL(request.url).pathname}`;
    // a file upload (multipart) is not read here: jsdom file bodies do not stream in tests
    const upload = (request.headers.get('content-type') ?? '').startsWith('multipart/');
    const text = upload ? '[file upload]' : await request.clone().text();
    let body: unknown;
    try {
      body = text ? JSON.parse(text) : undefined;
    } catch {
      body = text; // a file upload (multipart) is not JSON
    }
    calls.push({ key, body });
    const handler = routes[key];
    return handler ? handler(request) : problem(404, 'NOT_FOUND');
  });
  return {
    fetch: fetch as unknown as typeof globalThis.fetch,
    calls,
    count: (key: string) => calls.filter((c) => c.key === key).length,
  };
}

export const tokens: TokenResult = { accessToken: 'access-1', expiresInSeconds: 600, personId: ME.personId };

/** A session that renews successfully (signed in) or is refused (signed out, `expired` when it had one before). */
export function testSession(signedIn: boolean, hadSession = false): Session {
  return createSession({
    client: 'WEB',
    renewCall: async () => {
      if (signedIn) return tokens;
      throw new ApiError({ status: 401, code: 'UNAUTHORIZED', message: 'no' });
    },
    hint: { get: () => hadSession, set: () => undefined, clear: () => undefined },
    timers: { setTimeout: () => 0, clearTimeout: () => undefined },
  });
}

export function renderApp(
  ui: ReactElement,
  options: {
    fetch: typeof globalThis.fetch;
    signedIn?: boolean;
    hadSession?: boolean;
    session?: Session;
    /** Start the session before rendering, as RequireSession does in the app. */
    start?: boolean;
  },
) {
  const session = options.session ?? testSession(options.signedIn ?? true, options.hadSession);
  if (options.start) void session.start();
  const client = createHspClient({ baseUrl: 'http://api.test', fetch: options.fetch, session });
  return {
    session,
    ...render(
      <Providers client={client} session={session}>
        {ui}
      </Providers>,
    ),
  };
}
