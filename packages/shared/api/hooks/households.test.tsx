// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { createHspClient } from '../client';
import {
  historyQueryKey,
  useAddFamily,
  useAddMyFamily,
  useAddOwner,
  useConfirmProposals,
  useCorrectDates,
  useEndLink,
  useEndMyFamily,
  useEndPreview,
  useFlatHistory,
  useMakePrimary,
  useMoveOut,
  useMyFlats,
  useProposals,
  useRemoveLink,
  useStartTenancy,
  useTransfer,
  useUpdateTenancy,
  useAddCoTenant,
} from './households';
import { flatQueryKey } from './structure';

const FLAT = '11111111-1111-4111-8111-111111111111';
const LINK = '22222222-2222-4222-8222-222222222222';
const TENANCY = '33333333-3333-4333-8333-333333333333';
const details = { id: FLAT, label: 'A-1', version: 3 };
const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });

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

describe('household hooks (design 3.4 to 3.6)', () => {
  it('every write goes to its path and puts the answer flat into the cache', async () => {
    const s = setup(async (r) =>
      json(r.method === 'POST' && r.url.endsWith('/owners') ? 201 : 200, { flat: details, link: {}, ...details }),
    );
    const run = async <T,>(hook: () => { mutate: (v: T) => void; isSuccess: boolean }, value: T) => {
      const { result } = renderHook(hook, { wrapper: s.wrapper });
      result.current.mutate(value);
      await waitFor(() => expect(result.current.isSuccess).toBe(true));
    };
    await run(() => useAddOwner(s.client, FLAT), {
      flatVersion: 1,
      ownerSince: '2020-01-01',
      person: { memberId: 'm' },
    });
    await run(() => useTransfer(s.client, FLAT), {
      date: '2026-01-01',
      flatVersion: 1,
      newOwners: [{ memberId: 'm' }],
    });
    await run(() => useStartTenancy(s.client, FLAT), {
      flatVersion: 1,
      movedInOn: '2026-01-01',
      tenants: [{ memberId: 'm' }],
    });
    await run(() => useUpdateTenancy(s.client, FLAT, TENANCY), { policeVerification: 'DONE', version: 1 });
    await run(() => useAddCoTenant(s.client, FLAT, TENANCY), {
      movedInOn: '2026-01-01',
      person: { memberId: 'm' },
      version: 1,
    });
    await run(() => useMoveOut(s.client, FLAT, TENANCY), { date: '2026-01-01', version: 1 });
    await run(() => useAddFamily(s.client, FLAT), {
      familyRelation: 'SON',
      household: 'OWNER',
      person: { memberId: 'm' },
    });
    await run(() => useEndLink(s.client, FLAT), { linkId: LINK, date: '2026-01-01', version: 1 });
    await run(() => useMakePrimary(s.client, FLAT), { linkId: LINK, version: 1 });
    await run(() => useCorrectDates(s.client, FLAT), { linkId: LINK, movedInOn: '2020-01-01', version: 1 });
    await run(() => useRemoveLink(s.client, FLAT), { linkId: LINK, version: 1 });
    expect(s.calls()).toEqual([
      `POST /api/v1/flats/${FLAT}/owners`,
      `POST /api/v1/flats/${FLAT}/transfer`,
      `POST /api/v1/flats/${FLAT}/tenancy`,
      `PUT /api/v1/flats/${FLAT}/tenancy/${TENANCY}`,
      `POST /api/v1/flats/${FLAT}/tenancy/${TENANCY}/tenants`,
      `POST /api/v1/flats/${FLAT}/tenancy/${TENANCY}/move-out`,
      `POST /api/v1/flats/${FLAT}/family`,
      `POST /api/v1/flats/${FLAT}/links/${LINK}/end`,
      `POST /api/v1/flats/${FLAT}/links/${LINK}/primary`,
      `PUT /api/v1/flats/${FLAT}/links/${LINK}/dates`,
      `DELETE /api/v1/flats/${FLAT}/links/${LINK}?version=1`,
    ]);
    expect(s.queryClient.getQueryData(flatQueryKey(FLAT))).toMatchObject({ id: FLAT });
  });

  it('a move-out marks the history, the people and me as stale', async () => {
    const s = setup(async () => json(200, details));
    s.queryClient.setQueryData(historyQueryKey(FLAT), { items: [] });
    const { result } = renderHook(() => useMoveOut(s.client, FLAT, TENANCY), { wrapper: s.wrapper });
    result.current.mutate({ date: '2026-01-01', version: 1 });
    await waitFor(() => expect(result.current.isSuccess).toBe(true));
    expect(s.queryClient.getQueryState(historyQueryKey(FLAT))?.isInvalidated).toBe(true);
  });

  it('the history, the preview, my flats and the proposals are read with their parameters', async () => {
    const s = setup(async (r) =>
      json(
        200,
        r.url.includes('my-flats')
          ? []
          : { items: [], page: 0, size: 10, totalItems: 0, losingAccess: [], endingLinks: [] },
      ),
    );
    const h = renderHook(() => useFlatHistory(s.client, FLAT, 2), { wrapper: s.wrapper });
    await waitFor(() => expect(h.result.current.isSuccess).toBe(true));
    const idle = renderHook(() => useEndPreview(s.client, FLAT, null), { wrapper: s.wrapper });
    expect(idle.result.current.fetchStatus).toBe('idle');
    const p = renderHook(() => useEndPreview(s.client, FLAT, { scope: 'LINK', linkId: LINK }), { wrapper: s.wrapper });
    await waitFor(() => expect(p.result.current.isSuccess).toBe(true));
    const m = renderHook(() => useMyFlats(s.client), { wrapper: s.wrapper });
    await waitFor(() => expect(m.result.current.isSuccess).toBe(true));
    const l = renderHook(() => useProposals(s.client, 1), { wrapper: s.wrapper });
    await waitFor(() => expect(l.result.current.isSuccess).toBe(true));
    expect(s.calls()).toEqual(
      [
        `GET /api/v1/flats/${FLAT}/history?page=2&size=10`,
        `POST /api/v1/flats/${FLAT}/end-preview`,
        '/api/v1/my-flats',
        '/api/v1/flat-link-proposals?page=1&size=20',
      ].map((c) => (c.startsWith('/') ? `GET ${c}` : c)),
    );
  });

  it('my family, confirming proposals', async () => {
    const s = setup(async () => json(200, { linked: 2, flat: {}, invited: false }));
    const a = renderHook(() => useAddMyFamily(s.client, FLAT), { wrapper: s.wrapper });
    a.result.current.mutate({
      familyRelation: 'SON',
      mobile: '+919876543210',
      email: 'asha@example.in',
      name: 'Asha Patil',
    });
    await waitFor(() => expect(a.result.current.isSuccess).toBe(true));
    const e = renderHook(() => useEndMyFamily(s.client, FLAT), { wrapper: s.wrapper });
    e.result.current.mutate({ linkId: LINK, date: '2026-01-01', version: 2 });
    await waitFor(() => expect(e.result.current.isSuccess).toBe(true));
    const c = renderHook(() => useConfirmProposals(s.client), { wrapper: s.wrapper });
    c.result.current.mutate({
      items: [{ memberId: 'm', memberVersion: 1, flatId: FLAT, relation: 'OWNER', household: 'OWNER' }],
    });
    await waitFor(() => expect(c.result.current.isSuccess).toBe(true));
    expect(s.calls()).toEqual([
      `POST /api/v1/my-flats/${FLAT}/family`,
      `POST /api/v1/my-flats/${FLAT}/family/${LINK}/end`,
      'POST /api/v1/flat-link-proposals/confirm',
    ]);
  });
});
