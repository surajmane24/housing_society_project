// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { createHspClient } from '../client';
import { meQueryKey } from './auth';
import { useLoginEmailChange } from './loginEmail';
import { useChangePersonEmail } from './people';

const BASE = '/api/v1/me/login-email/change';
const json = (status: number, body: unknown) =>
  new Response(status === 204 ? null : JSON.stringify(body), {
    status,
    headers: { 'content-type': status >= 400 ? 'application/problem+json' : 'application/json' },
  });

function setup(answers: Record<string, () => Response | Promise<Response>>) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
  const sent: { call: string; body: string }[] = [];
  const fetch = vi.fn(async (r: Request) => {
    const call = `${r.method} ${new URL(r.url).pathname.replace(BASE, '')}`;
    sent.push({ call, body: await r.clone().text() });
    return answers[call]!();
  });
  const client = createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch });
  return { client, wrapper, queryClient, sent, calls: () => sent.map((s) => s.call) };
}

describe('useLoginEmailChange (F-025 US-8)', () => {
  it('goes through both mailboxes and puts the new profile in the cache', async () => {
    const s = setup({
      'GET ': () => json(200, { step: 'NONE', hasAddress: true }),
      'POST ': () => json(202, { step: 'PROVE_CURRENT', hasAddress: true }),
      'POST /current-code': () => json(200, { step: 'ENTER_NEW', hasAddress: true }),
      'POST /new-address': () => json(202, { step: 'PROVE_NEW', hasAddress: true }),
      'POST /new-code': () => json(200, { name: 'Asha', email: 'new@example.in' }),
    });
    const { result } = renderHook(() => useLoginEmailChange(s.client), { wrapper: s.wrapper });
    await waitFor(() => expect(result.current.state?.step).toBe('NONE'));
    await act(async () => void (await result.current.start()));
    expect(result.current.state?.step).toBe('PROVE_CURRENT');
    expect(result.current.secondsLeft).toBe(60);
    await act(async () => void (await result.current.proveCurrent('123456')));
    expect(result.current.state?.step).toBe('ENTER_NEW');
    expect(result.current.secondsLeft).toBe(0);
    await act(async () => void (await result.current.sendToNew('new@example.in')));
    expect(result.current.changedTo).toBeNull();
    await act(async () => void (await result.current.finish('new@example.in', '654321')));
    expect(result.current.changedTo).toBe('new@example.in');
    expect(s.queryClient.getQueryData(meQueryKey)).toMatchObject({ email: 'new@example.in' });
    expect(s.sent.at(-1)!.body).toBe('{"email":"new@example.in","code":"654321"}');
  });

  it('a wrong code keeps the step; a lost proof asks the server where the change stands', async () => {
    let step = 'PROVE_NEW';
    let code = 'EMAIL_CODE_WRONG';
    const s = setup({
      'GET ': () => json(200, { step, hasAddress: true }),
      'POST /new-code': () => json(409, { status: 409, code, triesLeft: 4 }),
    });
    const { result } = renderHook(() => useLoginEmailChange(s.client), { wrapper: s.wrapper });
    await waitFor(() => expect(result.current.state?.step).toBe('PROVE_NEW'));
    await act(async () => expect(await result.current.finish('n@example.in', '111111')).toBe(false));
    expect(result.current.failure).toMatchObject({ code: 'EMAIL_CODE_WRONG' });
    expect(s.calls().filter((c) => c === 'GET ')).toHaveLength(1);
    step = 'NONE';
    code = 'EMAIL_CHANGE_NOT_PROVED';
    await act(async () => void (await result.current.finish('n@example.in', '111111')));
    expect(result.current.state?.step).toBe('NONE');
    expect(result.current.failure).toMatchObject({ code: 'EMAIL_CHANGE_NOT_PROVED' });
  });

  it('two quick presses send one request', async () => {
    const s = setup({
      'GET ': () => json(200, { step: 'NONE', hasAddress: true }),
      'POST ': () => json(202, { step: 'PROVE_CURRENT', hasAddress: true }),
    });
    const { result } = renderHook(() => useLoginEmailChange(s.client), { wrapper: s.wrapper });
    await waitFor(() => expect(result.current.state).toBeDefined());
    await act(async () => void (await Promise.all([result.current.start(), result.current.start()])));
    expect(s.calls().filter((c) => c === 'POST ')).toHaveLength(1);
  });
});

describe('useChangePersonEmail (F-025 US-9)', () => {
  it('sends the address with the version and the confirmation', async () => {
    const s = setup({ 'PUT /api/v1/people/p1/login-email': () => json(200, { id: 'p1', version: 5 }) });
    const { result } = renderHook(() => useChangePersonEmail(s.client, 'p1'), { wrapper: s.wrapper });
    await act(async () => void (await result.current.mutateAsync({ email: 'n@e.in', version: 4, confirmed: true })));
    expect(JSON.parse(s.sent[0]!.body)).toEqual({ email: 'n@e.in', version: 4, confirmed: true });
  });
});
