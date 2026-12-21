// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { createHspClient } from '../client';
import {
  inboxKey,
  UNREAD_COUNT_REFETCH_MS,
  useInboxItem,
  useInboxItems,
  useMarkAllRead,
  useMarkRead,
  useUnreadCount,
} from './notifications';

const ID = '11111111-1111-4111-8111-111111111111';
const item = {
  id: ID,
  type: 'BILL_ISSUED',
  category: 'BILLS_PAYMENTS',
  title: 'New bill',
  bodyStart: 'b',
  createdAt: '2026-12-16T07:00:00Z',
  read: true,
  body: 'b',
};
const json = (body: unknown) =>
  new Response(JSON.stringify(body), { status: 200, headers: { 'content-type': 'application/json' } });

function setup() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
  const fetch = vi.fn(async (r: Request) => {
    const path = new URL(r.url).pathname;
    if (path.endsWith('/unread-count')) return json({ count: 3 });
    if (path.endsWith('/read-all')) return json({ count: 2 });
    if (path.endsWith('/read') || path.endsWith(ID)) return json(item);
    return json({ items: [item], page: 0, size: 20, totalItems: 1 });
  });
  const client = createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch });
  const calls = () => fetch.mock.calls.map(([r]) => `${r.method} ${new URL(r.url).pathname}${new URL(r.url).search}`);
  return { client, wrapper, queryClient, calls };
}

describe('inbox hooks (F-010 N1 to N5)', () => {
  it('lists with only the filters that are set, reads the count and one item', async () => {
    const s = setup();
    const list = renderHook(() => useInboxItems(s.client, { page: 1, unreadOnly: false, category: '' }), {
      wrapper: s.wrapper,
    });
    await waitFor(() => expect(list.result.current.data?.totalItems).toBe(1));
    const count = renderHook(() => useUnreadCount(s.client), { wrapper: s.wrapper });
    await waitFor(() => expect(count.result.current.data).toBe(3));
    const one = renderHook(() => useInboxItem(s.client, ID), { wrapper: s.wrapper });
    await waitFor(() => expect(one.result.current.data?.title).toBe('New bill'));
    expect(s.calls()).toEqual([
      'GET /api/v1/me/inbox-items?page=1',
      'GET /api/v1/me/inbox-items/unread-count',
      `GET /api/v1/me/inbox-items/${ID}`,
    ]);
    expect(UNREAD_COUNT_REFETCH_MS).toBe(60_000);
  });

  it('marking read posts and refreshes the inbox and the count', async () => {
    const s = setup();
    const spy = vi.spyOn(s.queryClient, 'invalidateQueries');
    const read = renderHook(() => useMarkRead(s.client), { wrapper: s.wrapper });
    read.result.current.mutate(ID);
    await waitFor(() => expect(read.result.current.isSuccess).toBe(true));
    const all = renderHook(() => useMarkAllRead(s.client), { wrapper: s.wrapper });
    all.result.current.mutate();
    await waitFor(() => expect(all.result.current.data).toBe(2));
    expect(s.calls()).toEqual([`POST /api/v1/me/inbox-items/${ID}/read`, 'POST /api/v1/me/inbox-items/read-all']);
    expect(spy).toHaveBeenCalledWith({ queryKey: inboxKey });
    expect(s.queryClient.getQueryData([...inboxKey, 'item', ID])).toEqual(item);
  });
});
