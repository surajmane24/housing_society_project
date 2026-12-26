import { DASHBOARD_LINKS } from '@hsp/shared/constants';
import type { LinkParams } from '@hsp/shared/links';
import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactElement } from 'react';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import BillsPage from './(app)/bills/page';
import ComplaintsPage from './(app)/complaints/page';
import DuesPage from './(app)/dues/page';
import ExpensesPage from './(app)/expenses/page';
import PaymentsPage from './(app)/payments/page';

type Page = (props: { searchParams: Promise<LinkParams> }) => Promise<ReactElement>;
const PAGES: Record<string, Page> = {
  '/bills': BillsPage,
  '/complaints': ComplaintsPage,
  '/dues': DuesPage,
  '/expenses': ExpensesPage,
  '/payments': PaymentsPage,
};
const viewer = { ...ME, permissions: ['BILLS_VIEW', 'DUES_VIEW', 'EXPENSES_VIEW', 'COMPLAINTS_MANAGE'] };
const nothing = { items: [], page: 0, size: 20, totalItems: 0, waitingForMe: 0, countedTotal: '0.00' };

/** Opens an address as the browser does and gives the filters of the first request for the list, without page size and sort. */
async function open(address: string) {
  const url = new URL(address, 'http://hsp.test');
  const s = fakeServer({
    'GET /api/v1/me': () => json(viewer),
    'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
    [`GET /api/v1${url.pathname}`]: () => json(nothing),
    'GET /api/v1/complaints/handlers': () => json([]),
  });
  renderApp(await PAGES[url.pathname]!({ searchParams: Promise.resolve(Object.fromEntries(url.searchParams)) }), {
    fetch: s.fetch,
  });
  const asked = () =>
    (s.fetch as unknown as { mock: { calls: [Request][] } }).mock.calls
      .map(([r]) => new URL(r.url))
      .filter((u) => u.pathname === `/api/v1${url.pathname}`)
      .map((u) =>
        [...u.searchParams]
          .filter(([name]) => name !== 'size' && name !== 'sort')
          .map(([name, value]) => `${name}=${value}`)
          .sort(),
      );
  await waitFor(() => expect(asked().length).toBeGreaterThan(0));
  return asked;
}
const days = { from: '2026-12-01', to: '2026-12-31' };
const L = DASHBOARD_LINKS;
const billDates = ['billDateFrom=2026-12-01', 'billDateTo=2026-12-31'];

describe('a figure opens its list with exactly the filters the server test compares it with (F-012 AC-3.9, 4.3, 6.2, 7.1, 7.3)', () => {
  it.each([
    ['Billed', L.billed.to(days), [...billDates, 'status=ISSUED']],
    ['Monthly bills', L.billedMonthly.to(days), [...billDates, 'kind=MONTHLY', 'status=ISSUED']],
    ['One-time charges', L.billedOneTime.to(days), [...billDates, 'kind=ONE_TIME', 'status=ISSUED']],
    ['Received', L.received.to(days), ['receivedFrom=2026-12-01', 'receivedTo=2026-12-31', 'status=RECORDED']],
    ['Total dues', L.totalDues.to(), []],
    ['Overdue', L.overdue.to(), ['overdueOnly=true']],
    ['Overdue, over 90 days', L.overdueBand.to('OVER_90'), ['band=OVER_90', 'overdueOnly=true']],
    ['Advances', L.advances.to(), ['view=ADVANCE']],
    ['Spent', L.spent.to('2026-12'), ['month=2026-12', 'status=APPROVED', 'status=RECORDED']],
    [
      'Spent on water',
      L.spentCategory.to('2026-12', 'WATER'),
      ['category=WATER', 'month=2026-12', 'status=APPROVED', 'status=RECORDED'],
    ],
    ['Waiting', L.waiting.to('2026-12'), ['month=2026-12', 'status=WAITING_APPROVAL']],
    ['Open', L.complaintsNow.to('open'), ['status=OPEN']],
    ['Past target', L.complaintsNow.to('pastTarget'), ['pastTarget=true']],
    ['Unassigned', L.complaintsNow.to('unassigned'), ['assigned=NONE']],
    ['Raised, lift', L.raisedInCategory.to('LIFT', days), ['category=LIFT', 'from=2026-12-01', 'to=2026-12-31']],
  ])('%s', async (_name, address, filters) => {
    const asked = await open(address);
    expect(asked()[0]).toEqual(filters);
  });

  it('a made-up address opens the list as from the menu', async () => {
    expect((await open('/dues?band=D1_31&overdueOnly=yes&view=%3Cb%3E&wingId=x&page=7'))()[0]).toEqual([]);
  });

  it('"Clear filters" goes back to the list as from the menu, not to the link', async () => {
    const asked = await open(L.billed.to(days));
    expect(screen.getByLabelText('Bill date from')).toHaveValue('2026-12-01');
    expect(screen.getByLabelText('Bill date to')).toHaveValue('2026-12-31');
    await userEvent.click(await screen.findByRole('button', { name: 'Clear filters' }));
    await waitFor(() => expect(asked().at(-1)).toEqual([]));
    expect(screen.getByLabelText('Bill date from')).toHaveValue('');
  });
});
