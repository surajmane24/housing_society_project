import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME } from '@/test/server';
import { FlatAccountScreen } from './FlatAccountScreen';
import { account, payment } from './paymentTestData';
import { PaymentScreen } from './PaymentScreen';
import { PaymentsListScreen } from './PaymentsListScreen';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush, replace: jest.fn() }) }));

const admin = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'BILLS_VIEW', 'PAYMENTS_MANAGE', 'DUES_VIEW'] };
const viewer = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'BILLS_VIEW', 'DUES_VIEW'] };

beforeEach(() => mockPush.mockClear());

describe('flat account on the phone (S-28)', () => {
  it('shows the totals and the open dues, and opens the payment form', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
    });
    await renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    await screen.findByText('Account of flat BL-101');
    expect(screen.getAllByText('₹2,337.50').length).toBeGreaterThan(0);
    expect(screen.getByTestId('open-dues')).toBeTruthy();
    await fireEvent.press(await screen.findByTestId('record-payment'));
    expect(mockPush).toHaveBeenCalledWith('/dues/f1/pay');
  });

  it('a viewer has no record button', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
    });
    await renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    await screen.findByText('Account of flat BL-101');
    expect(screen.queryByTestId('record-payment')).toBeNull();
  });
});

describe('payment details on the phone (S-31)', () => {
  it('shows the two lists and no reverse button', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/payments/p1': () => json(payment()) });
    await renderApp(<PaymentScreen id="p1" />, { fetch: s.fetch });
    await screen.findByText('Receipt R/2026-27/000001');
    expect(screen.getByTestId('receipt-allocations')).toBeTruthy();
    expect(screen.getByTestId('current-use')).toBeTruthy();
    expect(screen.queryByText('Reverse this payment')).toBeNull();
  });

  it('a row that settled a one-time bill shows its number and title (F-006 AC-3.8)', async () => {
    const row = {
      kind: 'BILL',
      billId: 'b9',
      billKind: 'ONE_TIME',
      billNumber: '2026-27/000512',
      title: 'Lift repair',
      dueDate: '2027-01-07',
      amount: '162.50',
      outstandingAfter: '837.50',
    };
    const paid = payment({ receiptAllocations: [row], currentUse: null });
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/payments/p1': () => json(paid) });
    await renderApp(<PaymentScreen id="p1" />, { fetch: s.fetch });
    expect(await screen.findByText('2026-27/000512 · Lift repair')).toBeTruthy();
  });

  it('a resident view shows the folded OTHER row as "Other dues of the flat" (ruling 2)', async () => {
    const folded = payment({ currentUse: null, receiptAllocations: [{ kind: 'OTHER', amount: '6000.00' }] });
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/payments/p1': () => json(folded) });
    await renderApp(<PaymentScreen id="p1" />, { fetch: s.fetch });
    await screen.findByText('Receipt R/2026-27/000001');
    expect(screen.getByText('Other dues of the flat')).toBeTruthy();
    expect(screen.getByText('₹6,000.00')).toBeTruthy();
    expect(screen.queryByText('Advance')).toBeNull();
  });

  it('a reversed payment shows who and why, and nothing in use now', async () => {
    const reversed = payment({
      status: 'REVERSED',
      currentUse: [],
      reversal: {
        kind: 'PAYMENT_FAILED',
        reason: 'Cheque bounced',
        reversedAt: '2026-12-21T05:00:00Z',
        reversedByName: 'Meera Joshi',
      },
    });
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/payments/p1': () => json(reversed) });
    await renderApp(<PaymentScreen id="p1" />, { fetch: s.fetch });
    await screen.findByText(/Reason: Cheque bounced/);
    expect(screen.getByTestId('current-use-empty')).toBeTruthy();
  });
});

describe('the payments of the flat on its account on the phone (AC-9.4)', () => {
  const pay = (n: number, extra: Record<string, unknown> = {}) => ({
    id: 'p' + n,
    receiptNumber: 'R/2026-27/' + String(n).padStart(6, '0'),
    flatLabel: 'BL-101',
    amount: '1000.00',
    mode: 'UPI',
    receivedOn: '2026-12-10',
    status: 'RECORDED',
    ...extra,
  });

  it('lists them newest first with the reversed ones and their status, opens a receipt, and pages beyond ten', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
      'GET /api/v1/payments': (r: Request) => {
        const page = Number(new URL(r.url).searchParams.get('page'));
        const items =
          page === 0
            ? [pay(25, { status: 'REVERSED' }), ...Array.from({ length: 9 }, (_, i) => pay(24 - i))]
            : Array.from({ length: 10 }, (_, i) => pay(15 - i));
        return json({ items, page, size: 10, totalItems: 25, liveCount: 24, liveTotal: '24000.00' });
      },
    });
    await renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    await screen.findByTestId('flat-payment-p25');
    expect(screen.getByText('Payments of this flat')).toBeTruthy();
    expect(screen.getByText('10-Dec-2026 · UPI · Reversed')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('flat-payment-p25'));
    expect(mockPush).toHaveBeenCalledWith('/payments/p25');
    await fireEvent.press(screen.getByTestId('flat-payments-next'));
    await screen.findByTestId('flat-payment-p15');
    expect(screen.getByText('Page 2 of 3')).toBeTruthy();
  });

  it('says so when the flat has no payment', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
      'GET /api/v1/payments': () =>
        json({ items: [], page: 0, size: 10, totalItems: 0, liveCount: 0, liveTotal: '0.00' }),
    });
    await renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    await screen.findByText('No payments yet.');
  });
});

describe('payments list on the phone (S-30)', () => {
  it('shows the rows with the total that leaves reversed payments out, and opens a receipt', async () => {
    const item = {
      id: 'p1',
      receiptNumber: 'R/2026-27/000001',
      flatLabel: 'BL-101',
      amount: '2500.00',
      mode: 'UPI',
      receivedOn: '2026-12-20',
      status: 'RECORDED',
    };
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/payments': () =>
        json({ items: [item], page: 0, size: 20, totalItems: 1, liveCount: 1, liveTotal: '2500.00' }),
    });
    await renderApp(<PaymentsListScreen />, { fetch: s.fetch });
    await screen.findByText('BL-101');
    expect(screen.getByTestId('payments-summary').props.children).toContain('₹2,500.00');
    await fireEvent.press(screen.getByTestId('payment-p1'));
    expect(mockPush).toHaveBeenCalledWith('/payments/p1');
  });

  it('shows received from and the reference (the cheque number for a cheque) in each row (AC-6.1)', async () => {
    const item = (extra: Record<string, unknown>) => ({
      flatLabel: 'BL-101',
      amount: '2500.00',
      receivedOn: '2026-12-20',
      status: 'RECORDED',
      ...extra,
    });
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/payments': () =>
        json({
          items: [
            item({
              id: 'p1',
              receiptNumber: 'R/2026-27/000001',
              mode: 'UPI',
              reference: 'ABC123456',
              receivedFrom: 'Asha Rao',
            }),
            item({
              id: 'p2',
              receiptNumber: 'R/2026-27/000002',
              mode: 'CHEQUE',
              reference: '123456',
              receivedFrom: 'Bela Joshi',
            }),
          ],
          page: 0,
          size: 20,
          totalItems: 2,
          liveCount: 2,
          liveTotal: '5000.00',
        }),
    });
    await renderApp(<PaymentsListScreen />, { fetch: s.fetch });
    await screen.findByTestId('payment-from-p1');
    expect(screen.getByTestId('payment-from-p1').props.children).toBe('Asha Rao · Reference: ABC123456');
    expect(screen.getByTestId('payment-from-p2').props.children).toBe('Bela Joshi · Reference: 123456');
  });

  it('filters by the date received, from and to, and asks only with a complete day (AC-6.1)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/payments': () =>
        json({ items: [], page: 0, size: 20, totalItems: 0, liveCount: 0, liveTotal: '0.00' }),
    });
    await renderApp(<PaymentsListScreen />, { fetch: s.fetch });
    const queries = () =>
      ((s.fetch as jest.Mock).mock.calls as [Request][])
        .map(([r]) => new URL(r.url))
        .filter((u) => u.pathname === '/api/v1/payments')
        .map((u) => Object.fromEntries(u.searchParams.entries()));
    await fireEvent.changeText(await screen.findByTestId('filter-from'), '2026-12');
    await fireEvent.changeText(screen.getByTestId('filter-from'), '2026-12-01');
    await fireEvent.changeText(screen.getByTestId('filter-to'), '2026-12-31');
    await waitFor(() =>
      expect(queries().at(-1)).toMatchObject({ receivedFrom: '2026-12-01', receivedTo: '2026-12-31' }),
    );
    expect(queries().some((q) => q.receivedFrom === '2026-12')).toBe(false);
  });
});
