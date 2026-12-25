// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { createHspClient } from '../client';
import {
  useAllNotices,
  useDeleteNotice,
  useNotice,
  useNoticeAction,
  useNoticeAudience,
  useNoticeFeed,
  useNoticeReads,
  useNoticeReadSummary,
  useSaveNotice,
  useSeenNotice,
} from './notices';

const item = (id: string) => ({ id, type: 'NOTICE', title: id, isNew: true });

function setup(refuse = false) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
  let feeds = 0;
  const fetch = vi.fn(async (r: Request) => {
    const path = new URL(r.url).pathname;
    if (r.method !== 'GET' && refuse) return Response.json({ code: 'CONCURRENT_MODIFICATION' }, { status: 409 });
    if (r.method === 'DELETE') return new Response(null, { status: 204 });
    if (path === '/api/v1/notices' && r.method === 'GET') {
      // the second answer never comes: what the feed shows meanwhile is what the cache says
      if (++feeds > 1) return new Promise<Response>(() => undefined);
      return Response.json({ items: [item('n1'), item('n2')], page: 0, size: 20, totalItems: 2 });
    }
    if (path.endsWith('/audience')) return Response.json({ recipients: 5, urgentLeft: 3 });
    if (path.endsWith('/summary')) return Response.json({ readers: 5, read: 1, readBeforeUpdate: 0 });
    if (path.endsWith('/reads') || path.endsWith('/all-notices'))
      return Response.json({ items: [], page: 0, size: 20, totalItems: 0 });
    return Response.json({ id: 'n1', title: 'n1' });
  });
  const client = createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch });
  const calls = () => fetch.mock.calls.map(([r]) => `${r.method} ${new URL(r.url).pathname}${new URL(r.url).search}`);
  return { client, wrapper, queryClient, calls };
}

describe('notice hooks (F-008)', () => {
  it('after a notice was opened it is not New in the feed any more, at once (AC-8.7)', async () => {
    const { client, wrapper } = setup();
    const feed = renderHook(() => useNoticeFeed(client, {}), { wrapper });
    await waitFor(() => expect(feed.result.current.data?.items.map((n) => n.isNew)).toEqual([true, true]));
    const one = renderHook(() => useNotice(client, 'n1'), { wrapper });
    await waitFor(() => expect(one.result.current.data?.title).toBe('n1'));
    await waitFor(() => expect(feed.result.current.data?.items.map((n) => n.isNew)).toEqual([false, true]));
  });

  it('the notice that was read last is there without another request, which would be a reading (AC-9.4)', async () => {
    const { client, wrapper, calls } = setup();
    const seen = renderHook(() => useSeenNotice(client, 'n1'), { wrapper });
    expect(seen.result.current).toBeUndefined();
    expect(calls()).toEqual([]);
    renderHook(() => useNotice(client, 'n1'), { wrapper });
    await waitFor(() => expect(seen.result.current?.title).toBe('n1'));
    expect(calls()).toEqual(['GET /api/v1/notices/n1']);
  });

  it('a search text that is too short asks for nothing new', async () => {
    const { client, wrapper, calls } = setup();
    const { result, rerender } = renderHook(({ search }) => useAllNotices(client, { search }), {
      wrapper,
      initialProps: { search: '' },
    });
    await waitFor(() => expect(result.current.data).toBeDefined());
    rerender({ search: 'w' });
    expect(calls()).toEqual(['GET /api/v1/all-notices']);
    rerender({ search: 'wa' });
    await waitFor(() => expect(calls()).toEqual(['GET /api/v1/all-notices', 'GET /api/v1/all-notices?q=wa']));
  });

  it('the numbers of the read receipts are asked for only when they may be seen', async () => {
    const { client, wrapper, calls } = setup();
    renderHook(() => useNoticeReadSummary(client, 'n1', false), { wrapper });
    const list = renderHook(() => useNoticeReads(client, 'n1', { show: 'READ' }), { wrapper });
    await waitFor(() => expect(list.result.current.data).toBeDefined());
    expect(calls()).toEqual(['GET /api/v1/notices/n1/reads?show=READ']);
  });

  it.each([false, true])(
    'a write reads everything about notices again, also when it was refused: %s',
    async (refuse) => {
      const { client, wrapper, calls } = setup(refuse);
      renderHook(() => useNotice(client, 'n1'), { wrapper });
      await waitFor(() => expect(calls()).toHaveLength(1));
      const pin = renderHook(() => useNoticeAction(client), { wrapper });
      const save = renderHook(() => useSaveNotice(client), { wrapper });
      await act(() => pin.result.current.mutateAsync({ id: 'n1', action: 'pin', version: 1 }).catch(() => undefined));
      await waitFor(() => expect(calls().at(-1)).toBe('GET /api/v1/notices/n1'));
      const change = { title: 'abc', category: 'NEWS', text: 'abc', version: 2 } as const;
      await act(() => save.result.current.mutateAsync({ id: 'n1', change }).catch(() => undefined));
      await waitFor(() =>
        expect(calls()).toEqual([
          'GET /api/v1/notices/n1',
          'POST /api/v1/notices/n1/pin',
          'GET /api/v1/notices/n1',
          'PUT /api/v1/notices/n1',
          'GET /api/v1/notices/n1',
        ]),
      );
    },
  );

  it('numbers that were asked for before the own reading was recorded are asked for again (AC-11.1)', async () => {
    let recorded = 0;
    let summaries = 0;
    const fetch = vi.fn(async (r: Request) => {
      if (!r.url.endsWith('/summary')) {
        recorded = 1;
        return Response.json({ id: 'n1', title: 'n1' });
      }
      const read = recorded;
      // the first answer is slower than the notice
      if (++summaries === 1) await new Promise((resolve) => setTimeout(resolve, 50));
      return Response.json({ readers: 5, read, readBeforeUpdate: 0 });
    });
    const client = createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch });
    const { wrapper } = setup();
    const both = renderHook(() => ({ line: useNoticeReadSummary(client, 'n1'), one: useNotice(client, 'n1') }), {
      wrapper,
    });
    await waitFor(() => expect(both.result.current.line.data?.read).toBe(1));
  });

  it('a deleted draft is not asked for again', async () => {
    const { client, wrapper, calls } = setup();
    renderHook(() => useNotice(client, 'n1'), { wrapper });
    await waitFor(() => expect(calls()).toHaveLength(1));
    const del = renderHook(() => useDeleteNotice(client), { wrapper });
    await act(() => del.result.current.mutateAsync({ id: 'n1', version: 0 }));
    expect(calls()).toEqual(['GET /api/v1/notices/n1', 'DELETE /api/v1/notices/n1?version=0']);
  });

  it('the number of people is asked for each time (AC-4.1)', async () => {
    const { client, wrapper, calls } = setup();
    const audience = renderHook(() => useNoticeAudience(client), { wrapper });
    await act(() => audience.result.current.mutateAsync());
    await act(() => audience.result.current.mutateAsync());
    expect(calls()).toHaveLength(2);
  });
});
