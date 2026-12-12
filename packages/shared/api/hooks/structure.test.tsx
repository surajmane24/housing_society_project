// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { createHspClient } from '../client';
import {
  flatQueryKey,
  useCreateFlat,
  useDeleteFlat,
  useFlats,
  useSaveSociety,
  useUpdateWing,
  useWings,
} from './structure';
import { meQueryKey } from './auth';

const ID = '11111111-1111-4111-8111-111111111111';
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
  return { client, wrapper, queryClient, calls };
}

const flat = { id: ID, label: 'A-302', version: 1 };

describe('structure hooks', () => {
  it('useFlats sends only the filters that are set', async () => {
    const s = setup(async () => json(200, { items: [], page: 0, size: 20, totalItems: 0 }));
    const { result } = renderHook(
      () => useFlats(s.client, { search: 'a-3', wingId: ID, type: '', sort: 'label,desc', page: 2 }),
      { wrapper: s.wrapper },
    );
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(s.calls()).toEqual([`GET /api/v1/flats?search=a-3&wingId=${ID}&page=2&sort=label%2Cdesc`]);
  });

  it('a new flat is cached and the lists and wing counts are loaded again', async () => {
    const s = setup(async (r) =>
      r.method === 'POST' ? json(201, flat) : json(200, { items: [], page: 0, size: 20, totalItems: 0 }),
    );
    const wings = renderHook(() => useWings(s.client, {}), { wrapper: s.wrapper });
    await waitFor(() => expect(wings.result.current.isSuccess).toBe(true));
    const create = renderHook(() => useCreateFlat(s.client), { wrapper: s.wrapper });
    await act(async () => {
      await create.result.current.mutateAsync({} as never);
    });
    expect(s.queryClient.getQueryData(flatQueryKey(ID))).toEqual(flat);
    await waitFor(() => expect(s.calls().filter((c) => c.startsWith('GET /api/v1/wings'))).toHaveLength(2));
  });

  it('changing a wing loads the flat lists again, because their labels change', async () => {
    const s = setup(async (r) =>
      r.method === 'PUT'
        ? json(200, { id: ID, code: 'B', version: 2 })
        : json(200, { items: [], page: 0, size: 20, totalItems: 0 }),
    );
    const flats = renderHook(() => useFlats(s.client, {}), { wrapper: s.wrapper });
    await waitFor(() => expect(flats.result.current.isSuccess).toBe(true));
    const update = renderHook(() => useUpdateWing(s.client, ID), { wrapper: s.wrapper });
    await act(async () => {
      await update.result.current.mutateAsync({ code: 'B', version: 1 });
    });
    await waitFor(() => expect(s.calls().filter((c) => c.startsWith('GET /api/v1/flats'))).toHaveLength(2));
  });

  it('deleting a flat drops it from the cache and sends the version', async () => {
    const s = setup(async () => json(204, null));
    s.queryClient.setQueryData(flatQueryKey(ID), flat);
    const del = renderHook(() => useDeleteFlat(s.client), { wrapper: s.wrapper });
    await act(async () => {
      await del.result.current.mutateAsync({ id: ID, version: 7 });
    });
    expect(s.calls()).toEqual([`DELETE /api/v1/flats/${ID}?version=7`]);
    expect(s.queryClient.getQueryData(flatQueryKey(ID))).toBeUndefined();
  });

  it('saving the society profile reloads my session, which holds the society name', async () => {
    const s = setup(async () => json(200, { id: ID, name: 'Green', version: 3 }));
    const spy = vi.spyOn(s.queryClient, 'invalidateQueries');
    const save = renderHook(() => useSaveSociety(s.client), { wrapper: s.wrapper });
    await act(async () => {
      await save.result.current.mutateAsync({} as never);
    });
    expect(spy).toHaveBeenCalledWith({ queryKey: meQueryKey });
  });
});
