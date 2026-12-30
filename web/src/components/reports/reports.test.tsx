import { formatMonth, selectableFinancialYears, selectableMonths } from '@hsp/shared/format';
import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactElement } from 'react';
import { describe, expect, it } from 'vitest';
import CollectionsPage from '@/app/(app)/reports/collections-expenses/page';
import StatisticsPage from '@/app/(app)/reports/complaint-statistics/page';
import ReportsPage from '@/app/(app)/reports/page';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { person, statistics, yearReport, type RoleName } from './reportTestData';

const YEAR = 'GET /api/v1/reports/collections-expenses';
const STATISTICS = 'GET /api/v1/reports/complaint-statistics';

function open(page: ReactElement, roles: RoleName[], routes: Record<string, (r: Request) => Response> = {}) {
  const s = fakeServer({ 'GET /api/v1/me': () => json(person(...roles)), ...routes });
  renderApp(page, { fetch: s.fetch });
  return {
    ...s,
    asked: (key: string) =>
      (s.fetch as unknown as { mock: { calls: [Request][] } }).mock.calls
        .map(([r]) => new URL(r.url))
        .filter((u) => `GET ${u.pathname}` === key)
        .map((u) => u.search),
  };
}
const texts = (table: HTMLElement) =>
  within(table)
    .getAllByRole('row')
    .map((row) =>
      [...row.children].map((cell) => {
        // the lines a phone shows under the first cell are no part of the wide table
        const copy = cell.cloneNode(true) as HTMLElement;
        copy.querySelectorAll('[data-stacked], .sr-only').forEach((n) => n.remove());
        return copy.textContent;
      }),
    );

describe('the list of reports (F-012 AC-3.2 to 3.5)', () => {
  const MONEY = ['Collections and expenses', '/reports/collections-expenses'];
  const COMPLAINTS = ['Complaint statistics', '/reports/complaint-statistics'];
  it.each([
    [['SOCIETY_ADMIN'], [MONEY, COMPLAINTS]],
    [['TREASURER'], [MONEY]],
    [['COMMITTEE_MEMBER'], [COMPLAINTS]],
    [
      ['TREASURER', 'COMMITTEE_MEMBER'],
      [MONEY, COMPLAINTS],
    ],
  ] as [RoleName[], string[][]][])('%j sees %j', async (roles, links) => {
    open(<ReportsPage />, roles);
    await screen.findByRole('heading', { name: 'Reports' });
    expect(screen.getAllByRole('link').map((a) => [a.textContent, a.getAttribute('href')])).toEqual(links);
  });

  it.each([
    ['reports', <ReportsPage key="r" />, 'OWNER'],
    ['reports', <ReportsPage key="r" />, 'TENANT'],
    ['reports', <ReportsPage key="r" />, 'FAMILY_MEMBER'],
    ['collections and expenses', <CollectionsPage key="c" />, 'COMMITTEE_MEMBER'],
    ['collections and expenses', <CollectionsPage key="c" />, 'OWNER'],
    ['complaint statistics', <StatisticsPage key="s" />, 'TREASURER'],
    ['complaint statistics', <StatisticsPage key="s" />, 'TENANT'],
  ] as [string, ReactElement, RoleName][])('%s: no access for %s', async (_name, page, role) => {
    const s = open(page, [role]);
    expect(await screen.findByText('You do not have access')).toBeInTheDocument();
    expect(s.calls.map((c) => c.key)).toEqual(['GET /api/v1/me']);
  });
});

describe('collections and expenses of a year (S-60; AC-4.9, 5.5, 5.6)', () => {
  it('shows each month and the total row exactly as the server sends them', async () => {
    open(<CollectionsPage />, ['TREASURER'], { [YEAR]: () => json(yearReport()) });
    const [months, categories] = await screen.findAllByRole('table');
    expect(texts(months!)).toEqual([
      ['Month', 'Billed', 'Received', 'Spent', 'Received minus spent'],
      ['April 2026', '₹7,20,000.00', '₹6,90,500.00', '₹1,52,000.00', '₹5,38,500.00'],
      ['May 2026', '₹0.10', '₹0.00', '₹12,000.00', '\u2212₹12,000.00'],
      ['Total', '₹65,10,337.50', '₹61,48,900.00', '₹13,90,210.25', '₹47,58,689.75'],
    ]);
    expect(within(months!).getByText('minus ₹12,000.00')).toHaveClass('sr-only');
    expect(screen.getByRole('heading', { name: 'Spent by category (2026-27)' })).toBeInTheDocument();
    expect(texts(categories!)).toEqual([
      ['Category', 'Expenses', 'Amount'],
      ['Security', '9', '₹4,05,000.00'],
      ['Total', '', '₹13,90,210.25'],
    ]);
    // the today figures of AC-4.7 below the table
    expect(screen.getByTestId('dues-total')).toHaveTextContent('₹4,85,120.00');
    expect(screen.getByText('As on 26-Dec-2026, 11:40 AM')).toBeInTheDocument();
  });

  it('on a phone each amount stands under its month with its label', async () => {
    open(<CollectionsPage />, ['TREASURER'], { [YEAR]: () => json(yearReport()) });
    await screen.findByTestId('total-row');
    const lines = [...screen.getByTestId('total-row').querySelectorAll('[data-stacked]')].map((n) => n.textContent);
    expect(lines).toEqual(['Billed: ₹65,10,337.50', 'Received: ₹61,48,900.00', 'Spent: ₹13,90,210.25']);
  });

  it('opens with the current year and asks for the chosen one (AC-4.10)', async () => {
    const s = open(<CollectionsPage />, ['TREASURER'], { [YEAR]: () => json(yearReport()) });
    await screen.findByTestId('total-row');
    const years = selectableFinancialYears();
    await userEvent.selectOptions(screen.getByLabelText('Financial year'), years[1]!);
    await waitFor(() => expect(s.asked(YEAR)).toEqual([`?financialYear=${years[0]}`, `?financialYear=${years[1]}`]));
  });

  it('amounts the server leaves out have no column, no table and no ₹0.00 (AC-5.8)', async () => {
    open(<CollectionsPage />, ['TREASURER'], {
      [YEAR]: () =>
        json({
          ...yearReport(),
          spentByCategory: undefined,
          spentTotal: undefined,
          months: [{ month: '2026-04', billed: null, received: '1.00', spent: null, receivedMinusSpent: null }],
          total: { received: '1.00' },
        }),
    });
    expect(texts(await screen.findByRole('table'))).toEqual([
      ['Month', 'Received'],
      ['April 2026', '₹1.00'],
      ['Total', '₹1.00'],
    ]);
    expect(document.body.textContent).not.toMatch(/₹0\.00|Spent|Billed,/);
  });

  it('a failure has "Try again"', async () => {
    let broken = true;
    open(<CollectionsPage />, ['TREASURER'], {
      [YEAR]: () => (broken ? problem(403, 'ACCESS_DENIED') : json(yearReport())),
    });
    expect(await screen.findByText('The report could not be loaded.')).toBeInTheDocument();
    broken = false;
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByTestId('total-row')).toBeInTheDocument();
  });
});

describe('complaint statistics (S-61; AC-7.3, 7.4, 7.6)', () => {
  it('has all 11 categories, also those with 0, the total row and the figures of the period', async () => {
    open(<StatisticsPage />, ['COMMITTEE_MEMBER'], { [STATISTICS]: () => json(statistics()) });
    const rows = texts(await screen.findByRole('table'));
    expect(rows).toHaveLength(13);
    expect(rows[0]).toEqual(['Category', 'Raised in the period', 'Of these not closed today']);
    expect(rows[1]).toEqual(['Water supply and plumbing', '0 ›', '0']);
    expect(rows[3]).toEqual(['Lift', '4 ›', '1']);
    expect(rows[12]).toEqual(['Total', '31', '6']);
    expect(screen.getByRole('link', { name: 'Lift, 4, open All complaints' })).toHaveAttribute(
      'href',
      '/complaints?category=LIFT&from=2026-12-01&to=2026-12-31',
    );
    expect(screen.getByTestId('statistics-closed')).toHaveTextContent(
      'Closed in the period: 26 (Confirmed by the resident 15 · closed automatically 9 · withdrawn by the resident 2)',
    );
    expect(screen.getByText('Ratings given in the period: 4.2 (19 ratings)')).toBeInTheDocument();
  });

  it('one rating and none', async () => {
    let answer = statistics({ ratings: { average: 5, count: 1 } });
    open(<StatisticsPage />, ['COMMITTEE_MEMBER'], { [STATISTICS]: () => json(answer) });
    expect(await screen.findByText('Ratings given in the period: 5.0 (1 rating)')).toBeInTheDocument();
    answer = statistics({ ratings: { count: 0 } });
    await userEvent.selectOptions(screen.getByLabelText('Period'), formatMonth(selectableMonths()[1]!));
    expect(await screen.findByText('No ratings in this period')).toBeInTheDocument();
  });

  it('asks for a month or for a financial year, never for both', async () => {
    const s = open(<StatisticsPage />, ['COMMITTEE_MEMBER'], { [STATISTICS]: () => json(statistics()) });
    await screen.findByTestId('total-row');
    const year = selectableFinancialYears()[0]!;
    await userEvent.selectOptions(screen.getByLabelText('Period'), `Financial year ${year}`);
    await waitFor(() =>
      expect(s.asked(STATISTICS)).toEqual([`?month=${selectableMonths()[0]}`, `?financialYear=${year}`]),
    );
  });
});
