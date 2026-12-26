import path from 'node:path';
import { COMPLAINT_FIGURE_FILTERS, DASHBOARD_LINKS, DUES_BANDS } from '@hsp/shared/constants';
import { currentMonthIst, formatMonth, selectableMonths } from '@hsp/shared/format';
import { createI18n } from '@hsp/shared/i18n';
import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';
import { renderRouter } from 'expo-router/testing-library';
import { StyleSheet } from 'react-native';
import { fakeServer, json, ME, problem } from '@/test/server';
import { collections, complaints, incomeExpenses, person, type RoleName } from './reportTestData';

// The real app folder: the page, its permission, the menu and the lists behind the links are the ones of the app.
const APP_DIR = path.resolve(__dirname, '../../../app');
jest.mock('expo-secure-store', () => ({
  WHEN_UNLOCKED_THIS_DEVICE_ONLY: 'x',
  getItemAsync: async () => 'r1',
  setItemAsync: async () => undefined,
  deleteItemAsync: async () => undefined,
}));

const COLLECTIONS = 'GET /api/v1/dashboard/collections';
const INCOME = 'GET /api/v1/dashboard/income-expenses';
const COMPLAINTS = 'GET /api/v1/dashboard/complaints';
type Routes = Record<string, (r: Request) => Response | Promise<Response>>;
const none = { items: [], page: 0, size: 20, totalItems: 0 };

/** The app of a person at an address; a part he may not see answers 403, as the real server. */
async function open(roles: RoleName[], routes: Routes = {}, { url = '/dashboard', language = 'en' } = {}) {
  const me = { ...person(...roles), language };
  const guarded = (permission: string, answer: (month: string) => object) => (r: Request) =>
    me.permissions.includes(permission)
      ? json(answer(new URL(r.url).searchParams.get('month')!))
      : problem(403, 'ACCESS_DENIED');
  const s = fakeServer({
    'POST /api/v1/auth/refresh': () =>
      json({ accessToken: 'a', expiresInSeconds: 600, personId: ME.personId, refreshToken: 'r2' }),
    'GET /api/v1/me': () => json(me),
    [COLLECTIONS]: guarded('DUES_VIEW', collections),
    [INCOME]: guarded('EXPENSES_VIEW', incomeExpenses),
    [COMPLAINTS]: guarded('COMPLAINTS_MANAGE', complaints),
    'GET /api/v1/wings': () => json(none),
    'GET /api/v1/dues': () => json({ ...none, totalDues: '0.00', totalOverdue: '0.00', totalAdvance: '0.00' }),
    'GET /api/v1/complaints': () => json(none),
    'GET /api/v1/complaints/figures': () => json(complaints('2026-12').now),
    ...routes,
  });
  global.fetch = s.fetch;
  await renderRouter(APP_DIR, { initialUrl: url });
  /** The parameters of every request for an address, oldest first. */
  const asked = (key: string) =>
    (s.fetch as unknown as { mock: { calls: [Request][] } }).mock.calls
      .map(([r]) => ({ key: `${r.method} ${new URL(r.url).pathname}`, params: new URL(r.url).searchParams }))
      .filter((r) => r.key === key)
      .map(({ params }) => Object.fromEntries([...params].filter(([name]) => name !== 'size' && name !== 'sort')));
  return { ...s, asked };
}
const press = (testID: string) => act(async () => fireEvent.press(screen.getByTestId(testID)));
const PARTS = ['collections', 'income', 'complaints'];
const parts = () => PARTS.filter((name) => screen.queryByTestId(`part-${name}`));

interface Node {
  type: string;
  props: Record<string, unknown>;
  children: (Node | string)[] | null;
}
/** Every element of what is on the screen with the ones around it, as the phone gets it. */
function elements(node: Node | string, around: Node[] = []): { node: Node; around: Node[] }[] {
  if (typeof node === 'string') return [];
  return [{ node, around }, ...(node.children ?? []).flatMap((c) => elements(c, [...around, node]))];
}
const textOf = (node: Node | string): string =>
  typeof node === 'string' ? node : (node.children ?? []).map(textOf).join('');
const shown = () => {
  const tree = screen.toJSON() as unknown as Node | Node[];
  return [tree].flat();
};
const allText = () => shown().map(textOf).join('\n');

describe('dashboard on the phone: who sees which part (F-012 AC-12.1, 3.1 to 3.5)', () => {
  const MONEY = ['collections', 'income'];
  it.each([
    [['SOCIETY_ADMIN'], PARTS],
    [['TREASURER'], MONEY],
    [['COMMITTEE_MEMBER'], ['complaints']],
    [['TREASURER', 'COMMITTEE_MEMBER'], PARTS],
    [['OWNER', 'COMMITTEE_MEMBER'], ['complaints']],
  ] as [RoleName[], string[]][])('%j sees the parts %j and asks for no other', async (roles, wanted) => {
    const s = await open(roles);
    await screen.findByTestId('dashboard-title');
    await waitFor(() => expect(screen.queryByText('Loading…')).toBeNull());
    expect(parts()).toEqual(wanted);
    expect([COLLECTIONS, INCOME, COMPLAINTS].map((key) => s.count(key))).toEqual(
      PARTS.map((name) => (wanted.includes(name) ? 1 : 0)),
    );
    // in this order on the screen (AC-3.1)
    const order = shown()
      .flatMap((n) => elements(n))
      .map(({ node }) => String(node.props.testID ?? ''))
      .filter((id) => id.startsWith('part-'));
    expect(order).toEqual(wanted.map((name) => `part-${name}`));
    if (!wanted.includes('complaints')) expect(allText()).not.toMatch(/complaint/i);
    if (!wanted.includes('income')) expect(allText()).not.toMatch(/₹|dues|bill|spent/i);
  });

  it.each([[['OWNER']], [['TENANT']], [['FAMILY_MEMBER']], [['OWNER', 'FAMILY_MEMBER']]] as [RoleName[]][])(
    '%j has no access and no figure is asked for (AC-3.5)',
    async (roles) => {
      const s = await open(roles);
      expect(await screen.findByText('You do not have access')).toBeTruthy();
      expect(s.calls.filter((c) => c.key.includes('dashboard'))).toEqual([]);
    },
  );

  it('the menu opens it; it has no "Reports" (AC-12.3)', async () => {
    await open(['SOCIETY_ADMIN'], {}, { url: '/' });
    await screen.findByTestId('greeting');
    expect(screen.queryByTestId('menu-reports')).toBeNull();
    await press('menu-dashboard');
    expect(await screen.findByTestId('billed')).toBeTruthy();
  });

  it('a resident has no "Dashboard" in the menu (AC-3.5)', async () => {
    await open(['OWNER'], {}, { url: '/' });
    await screen.findByTestId('greeting');
    expect(screen.getByTestId('menu-my-dues')).toBeTruthy();
    expect(screen.queryByTestId('menu-dashboard')).toBeNull();
  });
});

describe('dashboard on the phone: the figures', () => {
  it('shows what the server answers, with its lines word by word (AC-12.1, 4.8, 5.3, 6.4)', async () => {
    await open(['SOCIETY_ADMIN']);
    await screen.findByTestId('billed');
    await screen.findByTestId('spent');
    await screen.findByTestId('raised');
    const texts = Object.fromEntries(
      shown()
        .flatMap((n) => elements(n))
        .filter(({ node }) => node.props.testID && node.type !== 'Text')
        .map(({ node }) => [node.props.testID, (node.children ?? []).map(textOf)]),
    );
    expect(texts).toMatchObject({
      billed: ['Billed', '₹99,99,999.99'],
      'billed-monthly': ['Monthly bills', '₹7,21,337.50'],
      'billed-one-time': ['One-time charges', '₹50,000.00'],
      outstanding: ['Still outstanding of these bills', '₹2,10,500.00'],
      received: ['Received from flats', '₹6,02,300.00', '412 payments'],
      'dues-total': ['Total dues', '₹99,99,999.99 ›', '61 flats'],
      'dues-overdue': ['Overdue dues (defaulters list)', '₹2,74,620.00 ›', '37 flats'],
      'dues-D1_30': ['1 to 30 days', '₹96,400.00 ›', '21 flats'],
      'dues-D31_60': ['31 to 60 days', '₹71,000.00 ›', '9 flats'],
      'dues-D61_90': ['61 to 90 days', '₹38,220.00 ›', '1 flat'],
      'dues-OVER_90': ['Over 90 days', '₹99,99,999.99 ›', '3 flats'],
      'dues-advances': ['Advances held', '₹18,400.00', '6 flats'],
      'income-received': ['Received from flats', '₹2,000.00'],
      spent: ['Spent', '₹99,99,999.99'],
      difference: ['Received minus spent', '\u2212₹99,99,999.99'],
      waiting: ['Waiting for approval', '1, ₹99,99,999.99', 'not in Spent'],
      'detail-ELECTRICITY': ['Electricity', '₹18,450.75 (Expenses: 2)'],
      'detail-SECURITY': ['Security', '₹99,99,999.99 (Expenses: 1)'],
      'detail-spent-total': ['Total', '₹99,99,999.99 (Expenses: 3)'],
      'complaints-open': ['Open', '7 ›'],
      'complaints-inProgress': ['In progress', '12 ›'],
      'complaints-resolved': ['Resolved, waiting for the resident', '4 ›'],
      'complaints-pastTarget': ['Past target', '3 ›'],
      'complaints-unassigned': ['Unassigned', '2 ›'],
      raised: ['Raised', '31'],
      closed: ['Closed', '26', 'Confirmed by the resident 15 · closed automatically 9 · withdrawn by the resident 2'],
    });
    for (const line of [
      'Total dues is what all flats owe today, from every month and from before HSP. It is not Billed minus Received of one month.',
      'HSP lists flats with dues past the due date. Whether a member is a defaulter under your bye-laws is for the committee to decide.',
      'Income that is not recorded in HSP (for example bank interest) is not included.',
      'Average rating of the last 90 days: 4.2 (38 ratings)',
    ])
      expect(screen.getByText(line)).toBeTruthy();
    expect(screen.getAllByText('As on 26-Dec-2026, 11:40 AM')).toHaveLength(2);
    expect(allText()).not.toMatch(/profit|surplus|balance/i);
    // a screen reader hears the sign and where a figure leads (AC-5.4, 13.8)
    expect(screen.getByTestId('difference').props.accessibilityLabel).toBe('Received minus spent, minus ₹99,99,999.99');
    expect(screen.getByTestId('dues-total').props.accessibilityLabel).toBe(
      'Total dues, ₹99,99,999.99, 61 flats, open the dues list',
    );
  });

  it('a figure the server leaves out has no line and is never ₹0.00 (AC-5.8)', async () => {
    await open(['TREASURER'], {
      [COLLECTIONS]: () => json({ ...collections('2026-12'), billed: undefined }),
      [INCOME]: () => json({ ...incomeExpenses('2026-12'), received: null, receivedMinusSpent: null }),
    });
    await screen.findByTestId('received');
    await screen.findByTestId('spent');
    for (const id of ['billed', 'billed-monthly', 'billed-one-time', 'outstanding', 'income-received', 'difference'])
      expect(screen.queryByTestId(id)).toBeNull();
    expect(allText()).not.toContain('₹0.00');
    expect(allText()).not.toContain('Income that is not recorded');
  });

  it('an empty society has ₹0.00 and 0, and nothing fails (AC-3.11)', async () => {
    const zero = { flats: 0, amount: '0.00' };
    await open(['SOCIETY_ADMIN'], {
      [COLLECTIONS]: () =>
        json({
          ...collections('2026-12'),
          billed: { total: '0.00', monthly: '0.00', oneTime: '0.00', outstanding: '0.00' },
          received: { count: 0, amount: '0.00' },
          dues: { total: zero, overdue: zero, advance: zero, bands: DUES_BANDS.map((band) => ({ band, ...zero })) },
        }),
      [INCOME]: () =>
        json({
          month: '2026-12',
          spent: { count: 0, amount: '0.00' },
          waiting: { count: 0, amount: '0.00' },
          byCategory: [],
          received: '0.00',
          receivedMinusSpent: '0.00',
        }),
      [COMPLAINTS]: () =>
        json({
          ...complaints('2026-12'),
          now: { open: 0, inProgress: 0, resolved: 0, pastTarget: 0, unassigned: 0, ratingCount: 0 },
          raised: 0,
          closed: { total: 0, confirmed: 0, auto: 0, withdrawn: 0 },
        }),
    });
    expect(await screen.findByTestId('billed')).toHaveTextContent('Billed₹0.00');
    expect(await screen.findByTestId('difference')).toHaveTextContent('Received minus spent₹0.00');
    expect(screen.getByText('No expenses are counted in this period.')).toBeTruthy();
    expect(await screen.findByTestId('raised')).toHaveTextContent('Raised0');
    expect(screen.getByText('No ratings yet')).toBeTruthy();
  });
});

describe('dashboard on the phone: links (AC-12.2)', () => {
  it('only the figures the table marks for the phone are links', async () => {
    await open(['SOCIETY_ADMIN']);
    await screen.findByTestId('billed');
    await screen.findByTestId('spent');
    await screen.findByTestId('raised');
    expect(screen.getAllByRole('link').map((l) => l.props.testID as string)).toEqual([
      'dues-total',
      'dues-overdue',
      ...DUES_BANDS.map((b) => `dues-${b}`),
      ...Object.keys(COMPLAINT_FIGURE_FILTERS).map((f) => `complaints-${f}`),
    ]);
    const onThePhone = Object.entries(DASHBOARD_LINKS).filter(([, link]) => link.mobile);
    expect(onThePhone.map(([name]) => name)).toEqual(['totalDues', 'overdue', 'overdueBand', 'complaintsNow']);
  });

  it.each([
    ['dues-total', 'GET /api/v1/dues', {}],
    ['dues-overdue', 'GET /api/v1/dues', { overdueOnly: 'true' }],
    ['dues-D31_60', 'GET /api/v1/dues', { overdueOnly: 'true', band: 'D31_60' }],
    ['dues-OVER_90', 'GET /api/v1/dues', { overdueOnly: 'true', band: 'OVER_90' }],
    ['complaints-open', 'GET /api/v1/complaints', { status: 'OPEN' }],
    ['complaints-inProgress', 'GET /api/v1/complaints', { status: 'IN_PROGRESS' }],
    ['complaints-resolved', 'GET /api/v1/complaints', { status: 'RESOLVED' }],
    ['complaints-pastTarget', 'GET /api/v1/complaints', { pastTarget: 'true' }],
    ['complaints-unassigned', 'GET /api/v1/complaints', { assigned: 'NONE' }],
  ])('%s opens its list with exactly its filters', async (figure, list, filters) => {
    const s = await open(['SOCIETY_ADMIN']);
    await screen.findByTestId(figure);
    await press(figure);
    await waitFor(() => expect(s.asked(list)).toEqual([filters]));
    // and "Clear filters" leads to the list as from the menu, not back to the link
    if (Object.keys(filters).length === 0) return;
    await act(async () => fireEvent.press(await screen.findByTestId('list-clear')));
    await waitFor(() => expect(s.asked(list).at(-1)).toEqual({}));
  });

  it.each([
    ['/dues?band=D1_31&overdueOnly=yes&view=%3Cb%3E&wingId=x&page=7', 'GET /api/v1/dues', {}],
    ['/complaints?figure=%3Cb%3E&status=OPEN&pastTarget=1e2', 'GET /api/v1/complaints', {}],
    // filters the phone does not show are not set behind the person's back
    ['/complaints?category=LIFT&from=2026-12-01&to=2026-12-31', 'GET /api/v1/complaints', {}],
    ['/complaints?pastTarget=true', 'GET /api/v1/complaints', { pastTarget: 'true' }],
  ])('the address %s', async (url, list, filters) => {
    const s = await open(['SOCIETY_ADMIN'], {}, { url });
    await waitFor(() => expect(s.asked(list)).toEqual([filters]));
  });

  it('back from a list the figures are asked for again, for the month chosen (AC-3.10)', async () => {
    let billed = '100.00';
    const s = await open(['TREASURER'], {
      [COLLECTIONS]: () =>
        json({ ...collections('2026-11'), billed: { ...collections('2026-11').billed!, total: billed } }),
    });
    expect(await screen.findByTestId('billed')).toHaveTextContent('Billed₹100.00');
    expect(s.count(COLLECTIONS)).toBe(1);
    const month = selectableMonths()[1]!;
    await press('month-change');
    await press(`month-${month}`);
    await waitFor(() => expect(s.count(COLLECTIONS)).toBe(2));
    await act(async () => fireEvent.press(await screen.findByTestId('dues-total')));
    await screen.findByTestId('list-title');
    billed = '60.00';
    await act(async () => router.back());
    await waitFor(() => expect(screen.getByTestId('billed')).toHaveTextContent('Billed₹60.00'));
    expect(s.asked(COLLECTIONS)).toEqual([{ month: currentMonthIst() }, { month }, { month }]);
    expect(s.count(COMPLAINTS)).toBe(0); // a part without permission is not asked for this way either
  });
});

describe('dashboard on the phone: month and failures', () => {
  it('opens with the current month, offers 60, and another month asks every part again (AC-3.7)', async () => {
    const s = await open(['SOCIETY_ADMIN']);
    await screen.findByTestId('billed');
    expect(screen.getByTestId('month-chosen').props.children).toBe(formatMonth(currentMonthIst()));
    await press('month-change');
    const months = selectableMonths();
    expect(within(screen.getByTestId('month')).getAllByRole('button')).toHaveLength(60);
    const oldest = months[59]!;
    await press(`month-${oldest}`);
    await waitFor(() => expect(screen.getAllByText(formatMonth(oldest))).toHaveLength(4)); // the chooser and three parts
    for (const key of [COLLECTIONS, INCOME, COMPLAINTS])
      expect(s.asked(key)).toEqual([{ month: currentMonthIst() }, { month: oldest }]);
  });

  it('a part that fails says so with "Try again"; the other parts stay (AC-3.12)', async () => {
    let broken = true;
    const s = await open(['SOCIETY_ADMIN'], {
      [INCOME]: () => (broken ? problem(403, 'ACCESS_DENIED') : json(incomeExpenses('2026-12'))),
    });
    await screen.findByTestId('billed');
    await screen.findByTestId('raised');
    expect(await screen.findByText('This part could not be loaded.')).toBeTruthy();
    broken = false;
    await press('retry-income');
    expect(await screen.findByTestId('spent')).toBeTruthy();
    expect([s.count(COLLECTIONS), s.count(COMPLAINTS)]).toEqual([1, 1]);
  });
});

/**
 * A test has no screen and measures no text. What it can prove for 390 px (AC-12.4): nothing on the way to a text has a fixed size, hides what is
 * too long, shrinks it, or puts it beside another one without wrapping; and the longest word, the amount, is narrower than what is left of
 * 390 px. How it looks on a real phone is DC-16 and is not passed.
 */
describe('dashboard on the phone: 390 px (AC-12.4)', () => {
  const FIXED = ['width', 'height', 'maxWidth', 'maxHeight'];

  it.each(['en', 'hi', 'mr'] as const)('%s: every amount whole, long labels wrap, no raw key', async (language) => {
    const { t } = createI18n(language);
    await open(['SOCIETY_ADMIN'], {}, { language });
    await screen.findByTestId('billed');
    await screen.findByTestId('spent');
    await screen.findByTestId('raised');
    await waitFor(() => expect(screen.getByTestId('dashboard-title')).toHaveTextContent(t('dashboard.title')));
    for (const key of ['dashboard.collections.outstanding', 'dues.overdueTitle', 'dashboard.income.difference'])
      expect(screen.getByText(t(key))).toBeTruthy();
    expect(allText()).not.toMatch(/dashboard\.|dues\.|expenses\.|complaints\.|common\./);
    // Total dues, over 90 days, Billed, Spent, the difference, waiting, Security, the total
    expect(allText().match(/₹99,99,999\.99/g)).toHaveLength(8);

    const inParts = shown()
      .flatMap((n) => elements(n))
      .filter(({ node }) => String(node.props.testID ?? '').startsWith('part-'))
      .flatMap(({ node }) => elements(node));
    const texts = inParts.filter(({ node }) => node.type === 'Text');
    expect(texts.length).toBeGreaterThan(50);
    for (const { node, around } of texts) {
      const what = textOf(node);
      expect([what, node.props.numberOfLines, node.props.adjustsFontSizeToFit]).toEqual([what, undefined, undefined]);
      let left = 390 - 2 * 24; // the frame of every screen, `AppScreen`
      for (const box of [...around, node]) {
        const style = StyleSheet.flatten(box.props.style as object) as Record<string, unknown>;
        expect([what, FIXED.filter((name) => style?.[name] !== undefined)]).toEqual([what, []]);
        expect([what, style?.overflow, style?.flexDirection]).toEqual([what, undefined, undefined]);
        left -= 2 * (Number(style?.padding ?? 0) + Number(style?.borderWidth ?? 0));
      }
      const { fontSize } = StyleSheet.flatten(node.props.style as object) as { fontSize: number };
      const amount = what.split(' ').find((word) => word.includes('₹'));
      // the whole font size for each character: a digit needs little more than half of it, a comma less
      if (amount) expect(amount.length * fontSize).toBeLessThan(left);
    }
  });
});
