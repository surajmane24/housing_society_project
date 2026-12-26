import { currentMonthIst, formatMonth, selectableMonths } from '@hsp/shared/format';
import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it } from 'vitest';
import DashboardPage from '@/app/(app)/dashboard/page';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { collections, complaints, incomeExpenses, person, type RoleName } from './reportTestData';

const COLLECTIONS = 'GET /api/v1/dashboard/collections';
const INCOME = 'GET /api/v1/dashboard/income-expenses';
const COMPLAINTS = 'GET /api/v1/dashboard/complaints';
type Routes = Record<string, (r: Request) => Response | Promise<Response>>;

/** The server of a person: a part he may not see answers 403, as the real one. */
function open(roles: RoleName[], routes: Routes = {}, more: string[] = []) {
  const me = person(...roles);
  me.permissions.push(...more);
  const guarded = (permission: string, answer: (r: Request) => Response) => (r: Request) =>
    me.permissions.includes(permission) ? answer(r) : problem(403, 'ACCESS_DENIED');
  const month = (r: Request) => new URL(r.url).searchParams.get('month')!;
  const s = fakeServer({
    'GET /api/v1/me': () => json(me),
    [COLLECTIONS]: guarded('DUES_VIEW', (r) => json(collections(month(r)))),
    [INCOME]: guarded('EXPENSES_VIEW', (r) => json(incomeExpenses(month(r)))),
    [COMPLAINTS]: guarded('COMPLAINTS_MANAGE', (r) => json(complaints(month(r)))),
    ...routes,
  });
  renderApp(<DashboardPage />, { fetch: s.fetch });
  return {
    ...s,
    months: (key: string) =>
      (s.fetch as unknown as { mock: { calls: [Request][] } }).mock.calls
        .map(([r]) => r)
        .filter((r) => `${r.method} ${new URL(r.url).pathname}` === key)
        .map(month),
  };
}
const headings = () => screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent);
const figure = async (testId: string) => screen.findByTestId(testId);

describe('dashboard: who sees which part (F-012 US-3)', () => {
  const MONEY = ['Bills and collections', 'Income and expenses'];
  it.each([
    [['SOCIETY_ADMIN'], [...MONEY, 'Complaints']], // AC-3.1, in this order
    [['TREASURER'], MONEY], // AC-3.2
    [['COMMITTEE_MEMBER'], ['Complaints']], // AC-3.3
    [
      ['TREASURER', 'COMMITTEE_MEMBER'],
      [...MONEY, 'Complaints'],
    ], // AC-3.4
    [['OWNER', 'COMMITTEE_MEMBER'], ['Complaints']],
  ] as [RoleName[], string[]][])('%j sees the parts %j and asks for no other', async (roles, parts) => {
    const s = open(roles);
    await waitFor(() => expect(headings()).toEqual(parts));
    await waitFor(() => expect(screen.queryByText('Loading…')).not.toBeInTheDocument());
    expect(s.count(COLLECTIONS)).toBe(parts.includes('Bills and collections') ? 1 : 0);
    expect(s.count(INCOME)).toBe(parts.includes('Income and expenses') ? 1 : 0);
    expect(s.count(COMPLAINTS)).toBe(parts.includes('Complaints') ? 1 : 0);
  });

  it('a Treasurer reads no word about complaints, a Committee member no amount', async () => {
    open(['TREASURER']);
    await figure('billed');
    await figure('spent');
    expect(document.body.textContent).not.toMatch(/complaint/i);
  });
  it('a Committee member reads no amount', async () => {
    open(['COMMITTEE_MEMBER']);
    await figure('raised');
    expect(document.body.textContent).not.toMatch(/₹|dues|bill|spent/i);
  });

  it.each([[['OWNER']], [['TENANT']], [['FAMILY_MEMBER']], [['OWNER', 'FAMILY_MEMBER']]] as [RoleName[]][])(
    '%j has no access and nothing is asked (AC-3.5)',
    async (roles) => {
      const s = open(roles);
      expect(await screen.findByText('You do not have access')).toBeInTheDocument();
      expect(s.calls.map((c) => c.key)).toEqual(['GET /api/v1/me']);
    },
  );
});

describe('dashboard: the figures (US-4 to US-7)', () => {
  it('bills and collections: every figure of 4.1 with its link (AC-4.1, 4.4, 4.6, 4.7, 3.9)', async () => {
    open(['TREASURER'], { [COLLECTIONS]: () => json(collections('2026-12')) });
    await figure('billed');
    const part = within(screen.getByTestId('part-collections'));
    const dates = 'billDateFrom=2026-12-01&billDateTo=2026-12-31';
    const links = part.getAllByRole('link').map((a) => [a.getAttribute('aria-label'), a.getAttribute('href')]);
    expect(links).toEqual([
      ['Billed, ₹7,71,337.50, open the bills list', `/bills?month=all&status=ISSUED&${dates}`],
      ['Monthly bills, ₹7,21,337.50, open the bills list', `/bills?month=all&status=ISSUED&${dates}&kind=MONTHLY`],
      ['One-time charges, ₹50,000.00, open the bills list', `/bills?month=all&status=ISSUED&${dates}&kind=ONE_TIME`],
      [
        'Still outstanding of these bills, ₹2,10,500.00, open the bills list',
        `/bills?month=all&status=ISSUED&${dates}`,
      ],
      [
        'Received from flats, ₹6,02,300.00, open the payments list',
        '/payments?status=RECORDED&receivedFrom=2026-12-01&receivedTo=2026-12-31',
      ],
      ['Total dues, ₹4,85,120.00, open the dues list', '/dues'],
      ['Overdue dues (defaulters list), ₹2,74,620.00, open the dues list', '/dues?overdueOnly=true'],
      ['Advances held, ₹18,400.00, open the dues list', '/dues?view=ADVANCE'],
      ['1 to 30 days, ₹96,400.00, open the dues list', '/dues?overdueOnly=true&band=D1_30'],
      ['31 to 60 days, ₹71,000.00, open the dues list', '/dues?overdueOnly=true&band=D31_60'],
      ['61 to 90 days, ₹38,220.00, open the dues list', '/dues?overdueOnly=true&band=D61_90'],
      ['Over 90 days, ₹69,000.00, open the dues list', '/dues?overdueOnly=true&band=OVER_90'],
    ]);
    expect(screen.getByTestId('received')).toHaveTextContent('412 payments');
    expect(screen.getByTestId('dues-total')).toHaveTextContent('61 flats');
    expect(screen.getByTestId('dues-overdue')).toHaveTextContent('37 flats');
    expect(screen.getByTestId('dues-D61_90')).toHaveTextContent('1 flat');
    expect(screen.getByTestId('dues-advances')).toHaveTextContent('6 flats');
    expect(part.getByText('As on 26-Dec-2026, 11:40 AM')).toBeInTheDocument();
  });

  it('says what Total dues is and who decides about defaulters, word by word (AC-4.8, 6.4)', async () => {
    open(['TREASURER']);
    await figure('billed');
    for (const line of [
      'Total dues is what all flats owe today, from every month and from before HSP. It is not Billed minus Received of one month.',
      'HSP lists flats with dues past the due date. Whether a member is a defaulter under your bye-laws is for the committee to decide.',
      'Income that is not recorded in HSP (for example bank interest) is not included.', // AC-5.3
    ])
      expect(await screen.findByText(line)).toBeInTheDocument();
  });

  it('income and expenses: a negative difference has a minus sign and the word, the categories have links (AC-5.2 to 5.7)', async () => {
    open(['TREASURER'], { [INCOME]: () => json(incomeExpenses('2026-12')) });
    expect(await figure('income-received')).toHaveTextContent('Received from flats₹2,000.00');
    expect(within(screen.getByTestId('income-received')).queryByRole('link')).not.toBeInTheDocument();
    expect(within(screen.getByTestId('spent')).getByRole('link')).toHaveAttribute(
      'href',
      '/expenses?month=2026-12&status=COUNTED',
    );
    const difference = within(screen.getByTestId('difference'));
    expect(difference.getByText('\u2212₹61,450.75')).toHaveAttribute('aria-hidden', 'true');
    expect(difference.getByText('minus ₹61,450.75')).toHaveClass('sr-only');
    const waiting = screen.getByTestId('waiting');
    expect(waiting).toHaveTextContent('Waiting for approval1, ₹12,500.00 ›not in Spent');
    expect(within(waiting).getByRole('link')).toHaveAttribute(
      'href',
      '/expenses?month=2026-12&status=WAITING_APPROVAL',
    );
    const rows = within(screen.getByTestId('spent-by-category')).getAllByRole('row');
    expect(rows.map((r) => r.textContent)).toEqual([
      'CategoryExpensesAmount',
      'Electricity2₹18,450.75',
      'Security1₹45,000.00',
      'Total3₹63,450.75',
    ]);
    expect(within(rows[2]!).getByRole('link')).toHaveAttribute(
      'href',
      '/expenses?month=2026-12&category=SECURITY&status=COUNTED',
    );
    expect(document.body.textContent).not.toMatch(/profit|surplus|balance/i);
  });

  it('complaints: the numbers of now with their links, raised and closed of the month (AC-7.1, 7.2)', async () => {
    open(['COMMITTEE_MEMBER'], { [COMPLAINTS]: () => json(complaints('2026-12')) });
    await figure('raised');
    const links = within(screen.getByTestId('part-complaints')).getAllByRole('link');
    expect(links.map((a) => [a.getAttribute('aria-label'), a.getAttribute('href')])).toEqual([
      ['Open, 7, open All complaints', '/complaints?figure=open'],
      ['In progress, 12, open All complaints', '/complaints?figure=inProgress'],
      ['Resolved, waiting for the resident, 4, open All complaints', '/complaints?figure=resolved'],
      ['Past target, 3, open All complaints', '/complaints?figure=pastTarget'],
      ['Unassigned, 2, open All complaints', '/complaints?figure=unassigned'],
    ]);
    expect(screen.getByText('Average rating of the last 90 days: 4.2 (38 ratings)')).toBeInTheDocument();
    expect(screen.getByText('As on 26-Dec-2026, 11:40 AM')).toBeInTheDocument();
    expect(screen.getByTestId('raised')).toHaveTextContent('Raised31');
    expect(screen.getByTestId('closed')).toHaveTextContent(
      'Closed26Confirmed by the resident 15 · closed automatically 9 · withdrawn by the resident 2',
    );
  });

  it('a figure the server leaves out, as null or not at all, has no line and is never ₹0.00 (AC-5.8)', async () => {
    const { billed: _, ...withoutBilled } = collections();
    open(['TREASURER'], {
      [COLLECTIONS]: () => json(withoutBilled),
      [INCOME]: () => json({ ...incomeExpenses(), received: null, receivedMinusSpent: null }),
    });
    await figure('received');
    await figure('spent');
    for (const id of ['billed', 'billed-monthly', 'billed-one-time', 'outstanding', 'income-received', 'difference'])
      expect(screen.queryByTestId(id)).not.toBeInTheDocument();
    expect(document.body.textContent).not.toContain('₹0.00');
    expect(document.body.textContent).not.toContain('Income that is not recorded');
  });

  it('an empty society has ₹0.00 and 0 everywhere, and nothing fails (AC-3.11)', async () => {
    const zero = { flats: 0, amount: '0.00' };
    open(['SOCIETY_ADMIN'], {
      [COLLECTIONS]: () =>
        json({
          ...collections(),
          billed: { total: '0.00', monthly: '0.00', oneTime: '0.00', outstanding: '0.00' },
          received: { count: 0, amount: '0.00' },
          dues: {
            total: zero,
            overdue: zero,
            advance: zero,
            bands: ['D1_30', 'D31_60', 'D61_90', 'OVER_90'].map((band) => ({ band, ...zero })),
          },
        }),
      [INCOME]: () =>
        json({
          ...incomeExpenses(),
          spent: { count: 0, amount: '0.00' },
          waiting: { count: 0, amount: '0.00' },
          byCategory: [],
          received: '0.00',
          receivedMinusSpent: '0.00',
        }),
      [COMPLAINTS]: () =>
        json({
          ...complaints(),
          now: { open: 0, inProgress: 0, resolved: 0, pastTarget: 0, unassigned: 0, ratingCount: 0 },
          raised: 0,
          closed: { total: 0, confirmed: 0, auto: 0, withdrawn: 0 },
        }),
    });
    expect(await figure('billed')).toHaveTextContent('₹0.00');
    expect(await figure('difference')).toHaveTextContent('Received minus spent₹0.00');
    expect(screen.getByTestId('waiting')).toHaveTextContent('0, ₹0.00');
    expect(screen.getByText('No expenses are counted in this period.')).toBeInTheDocument();
    expect(await figure('raised')).toHaveTextContent('Raised0');
    expect(screen.getByTestId('dues-overdue')).toHaveTextContent('0 flats');
    expect(screen.getByText('No ratings yet')).toBeInTheDocument();
  });
});

describe('dashboard: month, failures, fresh figures', () => {
  it('opens with the current month, offers 60, and another month asks every part again (AC-3.7)', async () => {
    const s = open(['SOCIETY_ADMIN']);
    await figure('billed');
    const chooser = screen.getByLabelText('Month');
    expect(chooser).toHaveValue(currentMonthIst());
    expect(
      within(chooser)
        .getAllByRole('option')
        .map((o) => o.getAttribute('value')),
    ).toEqual(selectableMonths());
    const oldest = selectableMonths()[59]!;
    await userEvent.selectOptions(chooser, oldest);
    await waitFor(() => expect(screen.getAllByRole('heading', { name: formatMonth(oldest) })).toHaveLength(3));
    for (const key of [COLLECTIONS, INCOME, COMPLAINTS]) expect(s.months(key)).toEqual([currentMonthIst(), oldest]);
    expect(within(screen.getByTestId('spent')).getByRole('link')).toHaveAttribute(
      'href',
      `/expenses?month=${oldest}&status=COUNTED`,
    );
  });

  it('while another month loads, the figures of the old one are gone', async () => {
    let answer: (r: Response) => void = () => undefined;
    open(['TREASURER'], {
      [COLLECTIONS]: (r) =>
        r.url.endsWith(currentMonthIst())
          ? json(collections(currentMonthIst()))
          : new Promise<Response>((resolve) => (answer = resolve)),
    });
    await figure('billed');
    const other = selectableMonths()[3]!;
    await userEvent.selectOptions(screen.getByLabelText('Month'), other);
    await waitFor(() => expect(screen.queryByTestId('billed')).not.toBeInTheDocument());
    answer(json(collections(other)));
    await figure('billed');
  });

  it('a part that fails says so with "Try again"; the other parts stay (AC-3.12)', async () => {
    let broken = true;
    const s = open(['SOCIETY_ADMIN'], {
      [INCOME]: () => (broken ? problem(403, 'ACCESS_DENIED') : json(incomeExpenses())),
    });
    await figure('billed');
    await figure('raised');
    const part = within(screen.getByTestId('part-income'));
    expect(await part.findByText('This part could not be loaded.')).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: 'Try again' })).toHaveLength(1);
    broken = false;
    await userEvent.click(part.getByRole('button', { name: 'Try again' }));
    await figure('spent');
    expect(s.count(COLLECTIONS)).toBe(1);
    expect(s.count(COMPLAINTS)).toBe(1);
  });

  it('opening it again asks again: no figure is kept (AC-3.10)', async () => {
    const me = person('TREASURER');
    let billed = '100.00';
    const s = fakeServer({
      'GET /api/v1/me': () => json(me),
      [COLLECTIONS]: () => json({ ...collections(), billed: { ...collections().billed, total: billed } }),
      [INCOME]: () => json(incomeExpenses()),
    });
    // the same app, so the same store of answers: another page and back
    function App() {
      const [on, setOn] = useState(true);
      return (
        <>
          <button onClick={() => setOn(!on)}>other page</button>
          {on && <DashboardPage />}
        </>
      );
    }
    renderApp(<App />, { fetch: s.fetch });
    expect(await figure('billed')).toHaveTextContent('₹100.00');
    await userEvent.click(screen.getByRole('button', { name: 'other page' }));
    billed = '60.00';
    await userEvent.click(screen.getByRole('button', { name: 'other page' }));
    expect(screen.queryByText('₹100.00')).not.toBeInTheDocument();
    expect(await figure('billed')).toHaveTextContent('₹60.00');
    expect(s.count(COLLECTIONS)).toBe(2);
  });
});
