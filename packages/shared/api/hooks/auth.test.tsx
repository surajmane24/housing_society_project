// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { createSession } from '../../auth/session';
import { createHspClient } from '../client';
import { useLogin, useLoginFlow, useLogout, useRequestCode } from './auth';

const wrapper = ({ children }: { children: ReactNode }) => (
  <QueryClientProvider client={new QueryClient({ defaultOptions: { mutations: { retry: false } } })}>
    {children}
  </QueryClientProvider>
);
const ID1 = '11111111-1111-4111-8111-111111111111';
const ID2 = '22222222-2222-4222-8222-222222222222';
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
      json(202, { codeRequestId: ID1, maskedMobile: '+91 ******3210', expiresInSeconds: 600, resendAfterSeconds: 60 }),
    );
    const { result } = renderHook(() => useRequestCode(client), { wrapper });
    result.current.mutate('9876543210');
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(result.current.data?.maskedMobile).toBe('+91 ******3210');
    expect(await fetch.mock.calls[0]![0].clone().json()).toEqual({ mobile: '9876543210' });
  });

  it('F-025 AC-12.3: the phone keeps the mark of a login and sends it with the next request, also after a log-out; web never has one', async () => {
    for (const clientType of ['MOBILE', 'WEB'] as const) {
      let mark: string | null = null;
      let token: string | null = null;
      const session = createSession({
        client: clientType,
        renewCall: async () => ({ accessToken: 'a', expiresInSeconds: 600, personId: 'p' }),
        ...(clientType === 'MOBILE' && {
          refreshTokenStore: {
            get: async () => token,
            set: async (v: string) => void (token = v),
            clear: async () => void (token = null),
          },
          deviceMarkStore: { get: async () => mark, set: async (v: string) => void (mark = v) },
        }),
      });
      const bodies: unknown[] = [];
      const client = createHspClient({
        baseUrl: 'http://x',
        session,
        fetch: (async (r: Request) => {
          bodies.push(await r.clone().json());
          return json(202, { codeRequestId: ID1, maskedMobile: 'x', expiresInSeconds: 600, resendAfterSeconds: 60 });
        }) as unknown as typeof globalThis.fetch,
      });
      const { result } = renderHook(() => useLoginFlow(client, session, clientType), { wrapper });
      await act(() => result.current.askForCode('9876543210'));
      await session.signIn({
        accessToken: 'tok',
        expiresInSeconds: 600,
        personId: 'p',
        ...(clientType === 'MOBILE' && { refreshToken: 'r', deviceMark: 'mark-1' }),
      });
      await session.signOut();
      await act(() => result.current.askForCode('9876543210'));
      expect(bodies).toEqual([
        { mobile: '9876543210' },
        clientType === 'MOBILE' ? { mobile: '9876543210', deviceMark: 'mark-1' } : { mobile: '9876543210' },
      ]);
    }
  });

  it('B-090: the phone sends the marks it has back as they are with the login too, and keeps the new text; web sends none', async () => {
    const old = `${'A'.repeat(43)}.${'b_-'.repeat(14)}c`;
    const next = Array.from({ length: 5 }, (_, i) => `${i}`.repeat(43)).join('.');
    for (const clientType of ['MOBILE', 'WEB'] as const) {
      let mark: string | null = old;
      const session = createSession({
        client: clientType,
        renewCall: async () => ({ accessToken: 'a', expiresInSeconds: 600, personId: 'p' }),
        ...(clientType === 'MOBILE' && {
          refreshTokenStore: { get: async () => null, set: async () => undefined, clear: async () => undefined },
          deviceMarkStore: { get: async () => mark, set: async (v: string) => void (mark = v) },
        }),
      });
      const bodies: unknown[] = [];
      const client = createHspClient({
        baseUrl: 'http://x',
        session,
        fetch: (async (r: Request) => {
          bodies.push(await r.clone().json());
          return json(200, {
            accessToken: 'tok',
            expiresInSeconds: 600,
            personId: 'p',
            ...(clientType === 'MOBILE' && { refreshToken: 'r', deviceMark: next }),
          });
        }) as unknown as typeof globalThis.fetch,
      });
      const { result } = renderHook(() => useLogin(client, session, clientType), { wrapper });
      const input = { codeRequestId: ID1, mobile: '9876543210', code: '123456' };
      await act(() => result.current.mutateAsync(input));
      expect(bodies).toEqual([{ ...input, client: clientType, ...(clientType === 'MOBILE' && { deviceMark: old }) }]);
      expect(await session.getDeviceMark()).toBe(clientType === 'MOBILE' ? next : null);
    }
  });

  it('a protected storage that fails stops neither the login nor a code request', async () => {
    const broken = () => Promise.reject(new Error('locked'));
    const session = createSession({
      client: 'MOBILE',
      renewCall: broken,
      refreshTokenStore: { get: async () => null, set: async () => undefined, clear: async () => undefined },
      deviceMarkStore: { get: broken, set: broken },
    });
    await session.signIn({
      accessToken: 'tok',
      expiresInSeconds: 600,
      personId: 'p',
      refreshToken: 'r',
      deviceMark: 'm',
    });
    expect(session.getState().status).toBe('signedIn');
    expect(await session.getDeviceMark()).toBeNull();
  });

  it('useLogin signs the session in', async () => {
    const { client, session } = setup(async () =>
      json(200, { accessToken: 'tok', expiresInSeconds: 600, personId: 'p9' }),
    );
    const { result } = renderHook(() => useLogin(client, session, 'WEB'), { wrapper });
    result.current.mutate({ codeRequestId: ID1, mobile: '9876543210', code: '123456' });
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

  it('F-010 AC-7.4: beforeEnd (the phone removes its push registration) runs first; its failure never stops the logout', async () => {
    for (const fails of [false, true]) {
      const order: string[] = [];
      const { client, session } = setup(async (r) => {
        order.push(new URL(r.url).pathname);
        return json(204, null);
      });
      await session.signIn({ accessToken: 'tok', expiresInSeconds: 600, personId: 'p' });
      const beforeEnd = async () => {
        order.push('beforeEnd');
        if (fails) throw new Error('offline');
      };
      const { result } = renderHook(() => useLogout(client, session, { beforeEnd }), { wrapper });
      result.current.mutate();
      await waitFor(() => expect(result.current.isSuccess).toBe(true));
      expect(order).toEqual(['beforeEnd', '/api/v1/auth/logout']);
      expect(session.getState()).toEqual({ status: 'signedOut', reason: 'loggedOut' });
    }
  });
});

describe('useLoginFlow', () => {
  it('goes from the number step to the code step, starts the countdown, and logs in with the code', async () => {
    const { client, session, fetch } = setup(async (r) =>
      r.url.endsWith('/auth/otp')
        ? json(202, {
            codeRequestId: ID1,
            maskedMobile: '+91 ******3210',
            expiresInSeconds: 600,
            resendAfterSeconds: 60,
          })
        : json(200, { accessToken: 'tok', expiresInSeconds: 600, personId: 'p1' }),
    );
    const { result } = renderHook(() => useLoginFlow(client, session, 'MOBILE'), { wrapper });
    expect(result.current.step).toEqual({ kind: 'mobile' });
    await expect(result.current.submitCode('123456')).rejects.toThrow('No code was asked for yet');

    await act(() => result.current.askForCode('+919876543210'));
    expect(result.current.step).toEqual({
      kind: 'code',
      mobile: '+919876543210',
      masked: '+91 ******3210',
      validMinutes: 10,
    });
    expect(result.current.secondsLeft).toBeGreaterThan(55);

    await act(() => result.current.submitCode('123456'));
    expect(session.getState()).toEqual({ status: 'signedIn', personId: 'p1' });
    const login = fetch.mock.calls.map((c) => c[0]).find((r) => r.url.endsWith('/auth/login'))!;
    expect(await login.clone().json()).toEqual({
      codeRequestId: ID1,
      mobile: '+919876543210',
      code: '123456',
      client: 'MOBILE',
    });

    act(() => result.current.changeNumber());
    expect(result.current.step).toEqual({ kind: 'mobile' });
    await expect(result.current.submitCode('123456')).rejects.toThrow('No code was asked for yet');
  });

  it('"Send again" replaces the id: the next code is entered with the new id only (SEC-12)', async () => {
    let asked = 0;
    const { client, session, fetch } = setup(async (r) =>
      r.url.endsWith('/auth/otp')
        ? json(202, {
            codeRequestId: ++asked === 1 ? ID1 : ID2,
            maskedMobile: '+91 ******3210',
            expiresInSeconds: 600,
            resendAfterSeconds: 60,
          })
        : json(200, { accessToken: 'tok', expiresInSeconds: 600, personId: 'p1' }),
    );
    const { result } = renderHook(() => useLoginFlow(client, session, 'WEB'), { wrapper });
    await act(() => result.current.askForCode('+919876543210'));
    await act(() => result.current.sendAgain());
    await act(() => result.current.submitCode('654321'));
    const login = fetch.mock.calls.map((c) => c[0]).find((r) => r.url.endsWith('/auth/login'))!;
    expect(((await login.clone().json()) as { codeRequestId: string }).codeRequestId).toBe(ID2);
    // the id is in the memory of the hook only
    expect(JSON.stringify(result.current.step)).not.toContain(ID2);
  });
});
