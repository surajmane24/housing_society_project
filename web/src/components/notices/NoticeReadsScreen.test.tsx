import type { NoticeReadRow } from '@hsp/shared/api';
import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { NoticeReadsScreen } from './NoticeReadsScreen';
import { manager, NOTICE_ID, NOTICE_URL, page } from './noticeTestData';

const row = (over: object): NoticeReadRow =>
  ({
    memberId: 'm1',
    name: 'x',
    flats: [],
    relations: [],
    readAt: null,
    beforeLastUpdate: false,
    ...over,
  }) as unknown as NoticeReadRow;
const ROWS = [
  row({ name: 'Ramesh Kulkarni', flats: ['A-302', 'B-101'], relations: ['OWNER'], readAt: '2026-12-24T13:32:00Z' }),
  row({
    memberId: 'm2',
    name: 'Sunita Rao',
    flats: ['A-304'],
    relations: ['TENANT'],
    readAt: '2026-12-24T13:25:00Z',
    beforeLastUpdate: true,
  }),
  row({ memberId: 'm3', name: 'Imran Shaikh', flats: ['B-201'], relations: ['FAMILY_MEMBER', 'COMMITTEE'] }),
  row({ memberId: 'm4', name: 'Meera Joshi', relations: ['COMMITTEE'] }),
];
const server = (list: () => Response = () => json(page(ROWS))) =>
  fakeServer({
    'GET /api/v1/me': () => json(manager),
    [`GET ${NOTICE_URL}/reads/summary`]: () =>
      json({ readers: 4, read: 2, readBeforeUpdate: 1, flats: 4, flatsRead: 3 }),
    [`GET ${NOTICE_URL}/reads`]: list,
  });
const queries = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname.endsWith('/reads'))
    .map((u) => Object.fromEntries(u.searchParams));

describe('read receipts (S-54; F-008 US-11)', () => {
  it('shows one row per reader with all flats, the relation and when it was read (AC-11.2, 11.3)', async () => {
    renderApp(<NoticeReadsScreen id={NOTICE_ID} />, { fetch: server().fetch });
    const cells = (await screen.findAllByRole('row'))
      .slice(1)
      .map((r) => [...r.children].map((c) => c.lastChild?.textContent));
    expect(cells.map((c) => c.slice(1))).toEqual([
      ['A-302, B-101', 'Owner', 'Read 24-Dec-2026, 7:02 PM'],
      ['A-304', 'Tenant', 'Read 24-Dec-2026, 6:55 PM, before the last update'],
      ['B-201', 'Family member, Committee', 'Not read'],
      ['—', 'Committee', 'Not read'],
    ]);
    expect(await screen.findByTestId('read-line')).toHaveTextContent(
      'Read by 2 of 4 people · 3 of 4 flats (1 of them before the last update)',
    );
  });

  it('does not ask for the notice itself: that would be a reading (AC-9.4)', async () => {
    const s = server();
    renderApp(<NoticeReadsScreen id={NOTICE_ID} />, { fetch: s.fetch });
    await screen.findByText('Ramesh Kulkarni');
    expect(s.count(`GET ${NOTICE_URL}`)).toBe(0);
    expect(screen.queryByTestId('reads-title')).toBeNull();
    expect(screen.getByRole('link', { name: 'Back to the notice' })).toHaveAttribute('href', `/notices/${NOTICE_ID}`);
  });

  it.each([
    ['Read', 'READ'],
    ['Not read', 'NOT_READ'],
    ['Read before the last update', 'READ_BEFORE_UPDATE'],
  ])('filters by "%s" and searches by name or flat', async (label, value) => {
    const s = server(() => json(page([])));
    renderApp(<NoticeReadsScreen id={NOTICE_ID} />, { fetch: s.fetch });
    await userEvent.selectOptions(await screen.findByLabelText('Show'), label);
    await userEvent.type(screen.getByLabelText('Search'), 'A-3');
    await waitFor(() => expect(queries(s).at(-1)).toEqual({ show: value, q: 'A-3', size: '20' }));
    expect(await screen.findByText('Nobody fits these filters.')).toBeInTheDocument();
  });

  it('a draft has no read receipts (AC-11.7), an unknown notice is not available', async () => {
    renderApp(<NoticeReadsScreen id={NOTICE_ID} />, {
      fetch: server(() => problem(409, 'NOTICE_NOT_PUBLISHED')).fetch,
    });
    expect(await screen.findByText('This notice is not published yet.')).toBeInTheDocument();
    renderApp(<NoticeReadsScreen id={NOTICE_ID} />, { fetch: server(() => problem(404, 'NOT_FOUND')).fetch });
    expect(await screen.findByTestId('notice-gone')).toBeInTheDocument();
  });
});
