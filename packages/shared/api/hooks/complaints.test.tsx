// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { createHspClient } from '../client';
import {
  complaintsKey,
  myComplaintsKey,
  useComplaint,
  useComplaintFigures,
  useHandlerStep,
  useMyComplaint,
  useMyComplaints,
  useRaiserStep,
} from './complaints';
import { inboxKey } from './notifications';

const SECRET = 'internal note of the committee';

function setup(refuse = false) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
  const fetch = vi.fn(async (r: Request) => {
    const { pathname } = new URL(r.url);
    if (r.method !== 'GET' && refuse) return Response.json({ code: 'COMPLAINT_CHANGED' }, { status: 409 });
    if (pathname.endsWith('/figures')) return Response.json({ open: 1 });
    if (pathname === '/api/v1/my-complaints') return Response.json({ items: [], totalItems: 0 });
    return Response.json(
      pathname.startsWith('/api/v1/complaints')
        ? { id: 'c1', stateVersion: 2, timeline: [{ kind: 'NOTE', text: SECRET }] }
        : { id: 'c1', statusVersion: 1 },
    );
  });
  const client = createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch });
  const calls = () => fetch.mock.calls.map(([r]) => `${r.method} ${new URL(r.url).pathname}`);
  const cached = (key: readonly unknown[]) =>
    JSON.stringify(queryClient.getQueriesData({ queryKey: key as unknown[] }).map(([, data]) => data));
  return { client, wrapper, queryClient, calls, cached };
}

describe('complaint hooks (F-009)', () => {
  it('nothing a handler read is ever stored where the screens of a raiser look (AC-4.4)', async () => {
    const { client, wrapper, cached, calls } = setup();
    const { result } = renderHook(() => ({ one: useComplaint(client, 'c1'), step: useHandlerStep(client, 'c1') }), {
      wrapper,
    });
    await waitFor(() => expect(result.current.one.isSuccess).toBe(true));
    await act(() => result.current.step.mutateAsync({ step: 'start', key: 'k', stateVersion: 2 }));
    expect(cached(complaintsKey)).toContain(SECRET);
    expect(cached(myComplaintsKey)).toBe('[]');
    // and the other way round: opening the resident view starts empty, not from the handler's answer
    const mine = renderHook(() => useMyComplaint(client, 'c1'), { wrapper });
    expect(mine.result.current.data).toBeUndefined();
    await waitFor(() => expect(mine.result.current.data).toEqual({ id: 'c1', statusVersion: 1 }));
    expect(calls().filter((c) => c.includes('my-complaints'))).toEqual(['GET /api/v1/my-complaints/c1']);
  });

  it('a hook that is switched off asks for nothing', () => {
    const { client, wrapper, calls } = setup();
    renderHook(() => useComplaint(client, 'c1', false), { wrapper });
    expect(calls()).toEqual([]);
  });

  it('opening a complaint reads the Inbox again (AC-4.8)', async () => {
    const { client, wrapper, queryClient } = setup();
    const invalidate = vi.spyOn(queryClient, 'invalidateQueries');
    const { result } = renderHook(() => useMyComplaint(client, 'c1'), { wrapper });
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(invalidate).toHaveBeenCalledWith({ queryKey: inboxKey });
  });

  it.each([false, true])('after a step the lists and the numbers are read again (refused: %s)', async (refuse) => {
    const { client, wrapper, calls } = setup(refuse);
    const { result } = renderHook(
      () => ({
        figures: useComplaintFigures(client),
        mine: useMyComplaints(client, {}),
        step: useRaiserStep(client, 'c1'),
      }),
      { wrapper },
    );
    await waitFor(() => expect(result.current.mine.isSuccess && result.current.figures.isSuccess).toBe(true));
    await act(() =>
      result.current.step.mutateAsync({ step: 'confirm', key: 'k', statusVersion: 1 }).catch(() => undefined),
    );
    await waitFor(() => expect(calls().filter((c) => c === 'GET /api/v1/my-complaints')).toHaveLength(2));
    expect(calls().filter((c) => c.endsWith('/figures'))).toHaveLength(2);
  });

  it('a search text that is too short asks for nothing new', async () => {
    const { client, wrapper, calls } = setup();
    const { result, rerender } = renderHook(({ search }) => useMyComplaints(client, { search }), {
      wrapper,
      initialProps: { search: '' },
    });
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    rerender({ search: 'a' });
    expect(calls()).toHaveLength(1);
  });
});
