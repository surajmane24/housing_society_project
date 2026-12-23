import { currentMonthIst } from '@hsp/shared/format';
import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME } from '@/test/server';
import { billItem, oneTimeItem, TITLE } from './billTestData';
import { BillsListScreen } from './BillsListScreen';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));

const viewer = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'BILLS_VIEW', 'FLATS_VIEW'] };
const page = (items: unknown[], liveTotal = '3837.50') => ({
  items,
  page: 0,
  size: 20,
  totalItems: items.length,
  liveTotal,
});
const server = () =>
  fakeServer({
    'GET /api/v1/me': () => json(viewer),
    'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
    'GET /api/v1/bills': () =>
      json(
        page([
          billItem(),
          billItem({
            id: 'b2',
            billNumber: '2026-27/000002',
            flatLabel: 'BL-G01',
            status: 'CANCELLED',
            total: '1500.00',
          }),
        ]),
      ),
  });
const lastQuery = (s: ReturnType<typeof server>) => {
  const calls = (s.fetch as unknown as jest.Mock).mock.calls as [Request][];
  const url = new URL(calls.filter(([r]) => new URL(r.url).pathname === '/api/v1/bills').at(-1)![0].url);
  return Object.fromEntries(url.searchParams.entries());
};

beforeEach(() => mockPush.mockClear());

describe('bills on the phone (S-24; AC-12.1)', () => {
  it('shows flat, month, number, total and status, the summary with the live total, and opens a bill', async () => {
    const s = server();
    await renderApp(<BillsListScreen />, { fetch: s.fetch });
    await screen.findByText('BL-101');
    expect(screen.getByText('December 2026 · 2026-27/000001')).toBeTruthy();
    expect(screen.getByText('₹3,837.50')).toBeTruthy();
    expect(screen.getAllByTestId('bill-status').map((n) => n.props.children)).toEqual(['Issued', 'Cancelled']);
    expect(screen.getByTestId('bills-summary').props.children).toBe('2 bills · live total ₹3,837.50 · unpaid ₹0.00');
    await fireEvent.press(screen.getByLabelText('Open bill 2026-27/000001'));
    expect(mockPush).toHaveBeenCalledWith('/bills/b1');
  });

  it('asks the server for the search text, the month and the status', async () => {
    const s = server();
    await renderApp(<BillsListScreen />, { fetch: s.fetch });
    await screen.findByText('BL-101');
    await fireEvent.changeText(screen.getByTestId('search'), 'G01');
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ search: 'G01' }));
    await fireEvent.press(screen.getByTestId('filter-status-CANCELLED'));
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ search: 'G01', status: 'CANCELLED' }));
    await fireEvent.press(screen.getByTestId(`filter-month-${currentMonthIst()}`));
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ month: currentMonthIst(), status: 'CANCELLED' }));
  });

  it('the Billing screen says "You do not have access" without BILLS_VIEW', async () => {
    const { RequirePermission } = jest.requireActual('@/components/layout/RequirePermission');
    const s = fakeServer({ 'GET /api/v1/me': () => json({ ...ME, permissions: ['PROFILE_OWN'] }) });
    await renderApp(
      <RequirePermission permission="BILLS_VIEW">
        <BillsListScreen />
      </RequirePermission>,
      { fetch: s.fetch },
    );
    expect((await screen.findByTestId('forbidden')).props.children).toBe('You do not have access');
  });
});

describe('payment status on the phone (F-005 AC-7.1, 7.2)', () => {
  it('shows the payment status and what is unpaid on each bill, and filters by payment status', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/bills': () =>
        json({
          ...page([billItem({ paymentStatus: 'PARTLY_PAID', overdue: true, outstanding: '337.50' })]),
          outstandingTotal: '337.50',
        }),
    });
    await renderApp(<BillsListScreen />, { fetch: s.fetch });
    await screen.findByText('BL-101');
    expect(screen.getByTestId('payment-status-b1').props.children.join('')).toContain('Partly paid · Overdue');
    expect(screen.getByTestId('bills-summary').props.children).toContain('unpaid ₹337.50');
    await fireEvent.press(screen.getByTestId('filter-payment-UNPAID'));
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ paymentStatus: 'UNPAID' }));
    // the Overdue filter of AC-7.2
    await fireEvent.press(screen.getByTestId('filter-overdue-true'));
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ overdue: 'true' }));
  });
});

describe('one-time bills in the list on the phone (F-006 AC-4.3)', () => {
  it('shows the title of the charge where a monthly bill shows its month, and filters by kind', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/bills': () => json(page([billItem({ kind: 'MONTHLY' }), oneTimeItem()])),
    });
    await renderApp(<BillsListScreen />, { fetch: s.fetch });
    expect(await screen.findByText(`${TITLE} · 2026-27/000512`)).toBeTruthy();
    expect(screen.getByText('December 2026 · 2026-27/000001')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('filter-kind-ONE_TIME'));
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ kind: 'ONE_TIME' }));
  });
});
