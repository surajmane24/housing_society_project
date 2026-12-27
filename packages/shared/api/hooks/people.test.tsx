// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { createHspClient } from '../client';
import {
  personQueryKey,
  useChangeMobile,
  useEmailSummary,
  useInvite,
  usePeople,
  usePerson,
  usePersonAction,
  useUpdateMe,
  useUpdatePerson,
} from './people';
import { meQueryKey } from './auth';

const ID = '11111111-1111-4111-8111-111111111111';
const person = {
  id: ID,
  name: 'Asha',
  maskedMobile: '+91 ******3210',
  roles: ['OWNER'],
  status: 'ACTIVE',
  invitedAt: '2026-12-01T00:00:00Z',
  self: false,
  version: 4,
};
const json = (status: number, body: unknown) =>
  new Response(status === 204 ? null : JSON.stringify(body), {
    status,
    headers: { 'content-type': status >= 400 ? 'application/problem+json' : 'application/json' },
  });

function setup(handler: (r: Request) => Promise<Response>) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
  const fetch = vi.fn(handler);
  const client = createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch });
  const calls = () => fetch.mock.calls.map(([r]) => `${r.method} ${new URL(r.url).pathname}${new URL(r.url).search}`);
  return { client, wrapper, queryClient, calls, fetch };
}

describe('people hooks', () => {
  it('usePeople sends only the filters that are set, as query parameters', async () => {
    const s = setup(async () => json(200, { items: [person], page: 1, size: 5, totalItems: 6 }));
    const { result } = renderHook(
      () => usePeople(s.client, { search: 'asha', role: 'OWNER', status: '', page: 1, size: 5, sort: 'name,desc' }),
      { wrapper: s.wrapper },
    );
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(s.calls()).toEqual(['GET /api/v1/people?search=asha&role=OWNER&page=1&size=5&sort=name%2Cdesc']);
    expect(result.current.data?.totalItems).toBe(6);
  });

  it('usePerson reads one person by id', async () => {
    const s = setup(async () => json(200, person));
    const { result } = renderHook(() => usePerson(s.client, ID), { wrapper: s.wrapper });
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(s.calls()).toEqual([`GET /api/v1/people/${ID}`]);
  });

  it('useInvite posts and puts the new person into the cache', async () => {
    const s = setup(async () => json(201, person));
    const { result } = renderHook(() => useInvite(s.client), { wrapper: s.wrapper });
    result.current.mutate({ name: 'Asha', mobile: '+919876543210', email: 'asha@example.in', roles: ['TREASURER'] });
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(s.queryClient.getQueryData(personQueryKey(ID))).toMatchObject({ id: ID });
    expect(await s.fetch.mock.calls[0]![0].clone().json()).toMatchObject({ roles: ['TREASURER'] });
  });

  it('useEmailSummary asks for the number only when it may (F-025 AC-7.5)', async () => {
    const s = setup(async () => json(200, { cannotLogIn: 3 }));
    renderHook(() => useEmailSummary(s.client, false), { wrapper: s.wrapper });
    const { result } = renderHook(() => useEmailSummary(s.client, true), { wrapper: s.wrapper });
    await waitFor(() => expect(result.current.data).toEqual({ cannotLogIn: 3 }));
    expect(s.calls()).toEqual(['GET /api/v1/people/email-summary']);
  });

  it('useUpdatePerson and useChangeMobile put the changes and keep the answer', async () => {
    const s = setup(async () => json(200, { ...person, version: 5 }));
    const update = renderHook(() => useUpdatePerson(s.client, ID), { wrapper: s.wrapper });
    update.result.current.mutate({ name: 'Asha', roles: ['TREASURER'], version: 4 });
    await waitFor(() => expect(update.result.current.isSuccess).toBe(true));
    const mobile = renderHook(() => useChangeMobile(s.client, ID), { wrapper: s.wrapper });
    mobile.result.current.mutate({ mobile: '+919876543211', version: 5 });
    await waitFor(() => expect(mobile.result.current.isSuccess).toBe(true));
    expect(s.calls()).toEqual([`PUT /api/v1/people/${ID}`, `PUT /api/v1/people/${ID}/mobile`]);
  });

  it('usePersonAction calls the right path for each action; cancel removes the person from the cache', async () => {
    const s = setup(async (r) => (r.url.endsWith('/cancel') ? json(204, null) : json(200, person)));
    s.queryClient.setQueryData(personQueryKey(ID), person);
    const { result } = renderHook(() => usePersonAction(s.client, ID), { wrapper: s.wrapper });
    for (const action of ['deactivate', 'reactivate', 'renew'] as const) {
      result.current.mutate({ action, version: 4 });
      await waitFor(() => expect(s.calls().length).toBe(['deactivate', 'reactivate', 'renew'].indexOf(action) + 1));
    }
    result.current.mutate({ action: 'cancel', version: 4 });
    await waitFor(() => expect(s.calls().length).toBe(4));
    await waitFor(() => expect(s.queryClient.getQueryData(personQueryKey(ID))).toBeUndefined());
    expect(s.calls()).toEqual([
      `POST /api/v1/people/${ID}/deactivate`,
      `POST /api/v1/people/${ID}/reactivate`,
      `POST /api/v1/people/${ID}/invite/renew`,
      `POST /api/v1/people/${ID}/invite/cancel`,
    ]);
  });

  it('useUpdateMe replaces the cached profile', async () => {
    const s = setup(async () => json(200, { name: 'New Name', version: 9 }));
    const { result } = renderHook(() => useUpdateMe(s.client), { wrapper: s.wrapper });
    result.current.mutate({ name: 'New Name', language: 'en', version: 8 });
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(s.queryClient.getQueryData(meQueryKey)).toMatchObject({ name: 'New Name' });
    expect(s.calls()).toEqual(['PUT /api/v1/me']);
  });

  it('a conflict from the server is thrown as ApiError with its code', async () => {
    const s = setup(async () =>
      json(409, { status: 409, code: 'MOBILE_IN_USE', title: 'x', type: 'urn:x', existingPersonId: ID }),
    );
    const { result } = renderHook(() => useInvite(s.client), { wrapper: s.wrapper });
    result.current.mutate({ name: 'Asha', mobile: '+919876543210', email: 'asha@example.in', roles: ['TREASURER'] });
    await waitFor(() => expect(result.current.isError).toBe(true));
    expect(result.current.error).toMatchObject({
      status: 409,
      code: 'MOBILE_IN_USE',
      details: { existingPersonId: ID },
    });
  });
});
