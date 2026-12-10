// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { createSession } from '../../auth/session';
import { createHspClient } from '../client';
import { useLogin, useLogout, useRequestCode } from './auth';

const wrapper = ({ children }: { children: ReactNode }) => (
  <QueryClientProvider client={new QueryClient({ defaultOptions: { mutations: { retry: false } } })}>
    {children}
  </QueryClientProvider>
);
const json = (status: number, body: unknown) =>
  new Response(status === 204 ? null : JSON.stringify(body), {
    status,
    headers: { 'content-type': status >= 400 ? 'application/problem+json' : 'application/json' },
  });

function setup(handler: (r: Request) => Promise<Response>) {
  const session = createSession({
    client: 'WEB',
    renewCall: async () => ({ accessToken: 'a', expiresInSeconds: 600, personId: 'p' }),
  });
  const fetch = vi.fn(handler);
  const client = createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch, session });
  return { session, client, fetch };
}

describe('auth hooks', () => {
  it('useRequestCode posts the mobile number', async () => {
    const { client, fetch } = setup(async () =>
      json(202, { maskedMobile: '+91 ******3210', expiresInSeconds: 300, resendAfterSeconds: 60 }),
    );
    const { result } = renderHook(() => useRequestCode(client), { wrapper });
    result.current.mutate('9876543210');
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(result.current.data?.maskedMobile).toBe('+91 ******3210');
    expect(await fetch.mock.calls[0]![0].clone().json()).toEqual({ mobile: '9876543210' });
  });

  it('useLogin signs the session in', async () => {
    const { client, session } = setup(async () =>
      json(200, { accessToken: 'tok', expiresInSeconds: 600, personId: 'p9' }),
    );
    const { result } = renderHook(() => useLogin(client, session, 'WEB'), { wrapper });
    result.current.mutate({ mobile: '9876543210', code: '123456' });
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(session.getState()).toEqual({ status: 'signedIn', personId: 'p9' });
    expect(session.getAccessToken()).toBe('tok');
  });

  it('useLogout calls the API and then signs out; a 401 also signs out', async () => {
    for (const status of [204, 401]) {
      const { client, session } = setup(async () =>
        status === 204 ? json(204, null) : json(401, { code: 'UNAUTHORIZED', detail: 'x' }),
      );
      await session.signIn({ accessToken: 'tok', expiresInSeconds: 600, personId: 'p' });
      const { result } = renderHook(() => useLogout(client, session), { wrapper });
      result.current.mutate();
      await waitFor(() => expect(result.current.isSuccess).toBe(true));
      expect(session.getState()).toEqual({ status: 'signedOut', reason: 'loggedOut' });
    }
  });

  it('useLogout when the API is not reachable keeps the person signed in and reports the error (design 6.2)', async () => {
    const { client, session } = setup(async () => {
      throw new TypeError('down');
    });
    await session.signIn({ accessToken: 'tok', expiresInSeconds: 600, personId: 'p' });
    const { result } = renderHook(() => useLogout(client, session), { wrapper });
    result.current.mutate();
    await waitFor(() => expect(result.current.isError).toBe(true));
    expect(session.getState().status).toBe('signedIn');
    expect(session.getAccessToken()).toBe('tok');
  });
});
