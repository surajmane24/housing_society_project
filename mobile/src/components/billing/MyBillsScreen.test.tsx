import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { HomeScreen } from '@/components/home/HomeScreen';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME } from '@/test/server';
import { billItem, oneTimeItem, TITLE } from './billTestData';
import { MyBillsScreen } from './MyBillsScreen';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));

const resident = {
  ...ME,
  roles: ['OWNER'],
  permissions: ['PROFILE_OWN', 'SESSION_OWN', 'MY_BILLS'],
  flatLabels: ['BL-102', 'BL-103'],
};
const one = { flatId: 'f1', label: 'BL-102', relation: 'OWNER' };
const two = { flatId: 'f2', label: 'BL-103', relation: 'OWNER' };
const page = (flats: unknown[], items: unknown[]) => ({ flats, items, page: 0, size: 20, totalItems: items.length });
const lastQuery = (s: { fetch: unknown }) => {
  const calls = (s.fetch as jest.Mock).mock.calls as [Request][];
  const url = new URL(calls.filter(([r]) => new URL(r.url).pathname === '/api/v1/my-bills').at(-1)![0].url);
  return Object.fromEntries(url.searchParams.entries());
};

beforeEach(() => mockPush.mockClear());

describe('My bills on the phone (S-26; AC-13.1, 13.6)', () => {
  it('lists the bills with due date and status, cancelled ones included, and opens one', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills': () =>
        json(page([one], [billItem(), billItem({ id: 'b2', billNumber: '2026-27/000002', status: 'CANCELLED' })])),
    });
    await renderApp(<MyBillsScreen />, { fetch: s.fetch });
    await screen.findAllByText('BL-101');
    expect(screen.getAllByTestId('bill-status').map((n) => n.props.children)).toEqual(['Issued', 'Cancelled']);
    expect(screen.getAllByText('Due: 16-Dec-2026')).toHaveLength(2);
    await fireEvent.press(screen.getByLabelText('Open bill 2026-27/000001'));
    expect(mockPush).toHaveBeenCalledWith('/my-bills/b1');
  });

  it('shows the payment status and the outstanding amount of each live bill, and only "Cancelled" for a cancelled one (AC-7.1)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills': () =>
        json(
          page(
            [one],
            [
              billItem({ id: 'b1', paymentStatus: 'UNPAID', outstanding: '3837.50' }),
              billItem({ id: 'b2', paymentStatus: 'PARTLY_PAID', outstanding: '1000.00' }),
              billItem({ id: 'b3', paymentStatus: 'PAID', outstanding: '0.00' }),
              billItem({ id: 'b4', paymentStatus: 'UNPAID', overdue: true, outstanding: '500.00' }),
              billItem({ id: 'b5', status: 'CANCELLED' }),
            ],
          ),
        ),
    });
    await renderApp(<MyBillsScreen />, { fetch: s.fetch });
    const text = (id: string) => (screen.getByTestId('payment-status-' + id).props.children as string[]).join('');
    await screen.findByTestId('payment-status-b1');
    expect(text('b1')).toBe('Unpaid · ₹3,837.50');
    expect(text('b2')).toBe('Partly paid · ₹1,000.00');
    expect(text('b3')).toBe('Paid · ₹0.00');
    expect(text('b4')).toBe('Unpaid · Overdue · ₹500.00');
    expect(screen.queryByTestId('payment-status-b5')).toBeNull();
    expect(screen.getAllByTestId('bill-status').map((n) => n.props.children)).toContain('Cancelled');
  });

  it('a one-time bill shows the title of its charge, due date and what is unpaid (F-006 AC-6.1)', async () => {
    const item = oneTimeItem({ paymentStatus: 'PARTLY_PAID', outstanding: '837.50' });
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills': () => json(page([one], [item])),
    });
    await renderApp(<MyBillsScreen />, { fetch: s.fetch });
    expect(await screen.findByText(`${TITLE} · 2026-27/000512`)).toBeTruthy();
    expect(screen.getByText('Due: 07-Jan-2027')).toBeTruthy();
    expect((screen.getByTestId('payment-status-b9').props.children as string[]).join('')).toBe('Partly paid · ₹837.50');
    await fireEvent.press(screen.getByLabelText('Open bill 2026-27/000512'));
    expect(mockPush).toHaveBeenCalledWith('/my-bills/b9');
  });

  it('the flat filter shows only with two flats and asks for the chosen flat', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills': () => json(page([one, two], [billItem()])),
    });
    await renderApp(<MyBillsScreen />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('filter-flat-f2'));
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ flatId: 'f2' }));
  });

  it('no flat filter with one flat', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills': () => json(page([one], [billItem()])),
    });
    await renderApp(<MyBillsScreen />, { fetch: s.fetch });
    await screen.findAllByText('BL-101');
    expect(screen.queryByTestId('filter-flat')).toBeNull();
  });
});

describe('the phone menu shows Billing and My bills by role (AC-4.7, 13.5)', () => {
  const asServer = (me: object) => fakeServer({ 'GET /api/v1/me': () => json(me) });
  it('Treasurer or Society Admin: Billing, not My bills', async () => {
    const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'BILLING_MANAGE'] };
    await renderApp(<HomeScreen />, { fetch: asServer(admin).fetch });
    await screen.findByTestId('greeting');
    expect(screen.getByTestId('menu-bills')).toBeTruthy();
    expect(screen.queryByTestId('menu-my-bills')).toBeNull();
  });

  it('an owner or tenant with a flat: My bills, not Billing', async () => {
    await renderApp(<HomeScreen />, { fetch: asServer(resident).fetch });
    await screen.findByTestId('greeting');
    expect(screen.getByTestId('menu-my-bills')).toBeTruthy();
    expect(screen.queryByTestId('menu-bills')).toBeNull();
  });

  it('a family member or somebody without a flat has no My bills', async () => {
    const family = {
      ...ME,
      roles: ['FAMILY_MEMBER'],
      permissions: ['PROFILE_OWN', 'SESSION_OWN'],
      flatLabels: ['BL-102'],
    };
    await renderApp(<HomeScreen />, { fetch: asServer(family).fetch });
    await screen.findByTestId('greeting');
    expect(screen.queryByTestId('menu-my-bills')).toBeNull();
    const noFlat = { ...resident, flatLabels: [] };
    await renderApp(<HomeScreen />, { fetch: asServer(noFlat).fetch });
    await waitFor(() => expect(screen.queryAllByTestId('menu-my-bills')).toHaveLength(0));
  });
});
