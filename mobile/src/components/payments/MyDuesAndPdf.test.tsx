import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME } from '@/test/server';
import { MyDuesScreen } from './MyDuesScreen';
import { MyPaymentsScreen } from './MyPaymentsScreen';
import { PaymentScreen } from './PaymentScreen';
import { payment } from './paymentTestData';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush, replace: jest.fn() }) }));
const mockShare = jest.fn(async (file: unknown) => file !== undefined);
jest.mock('@/lib/saveOrShareFile', () => ({ saveOrShareFile: (f: unknown) => mockShare(f) }));

const viewer = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'MY_DUES'], flatLabels: ['BL-101'] };
const flat = (extra: Record<string, unknown> = {}) => ({
  flatId: 'f1',
  flatLabel: 'BL-101',
  relation: 'OWNER',
  totalDues: '3849.52',
  overdueAmount: '3849.52',
  advance: '0.00',
  dues: [
    {
      kind: 'BILL',
      billId: 'b1',
      billNumber: '2026-27/000002',
      billingMonth: '2027-02',
      dueDate: '2027-02-16',
      outstanding: '3849.52',
      overdue: true,
    },
  ],
  ...extra,
});

beforeEach(() => {
  mockPush.mockClear();
  mockShare.mockClear();
});

describe('My dues on the phone (S-33)', () => {
  it('an owner sees the figures and the open dues and opens the bill from My bills', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-dues': () => json({ flats: [flat({ openingDues: '800.00' })] }),
    });
    await renderApp(<MyDuesScreen />, { fetch: s.fetch });
    expect(await screen.findByTestId('my-dues-BL-101')).toBeTruthy();
    expect(screen.getAllByText('₹3,849.52').length).toBeGreaterThan(0);
    expect(screen.getByText('₹800.00')).toBeTruthy();
    await fireEvent.press(screen.getByRole('link', { name: /2027/ }));
    expect(mockPush).toHaveBeenCalledWith('/my-bills/b1');
    await fireEvent.press(screen.getByTestId('open-my-payments'));
    expect(mockPush).toHaveBeenCalledWith('/my-payments');
  });

  it('a one-time bill is among the open dues with its title (F-006 AC-6.3)', async () => {
    const due = {
      kind: 'BILL',
      billId: 'b9',
      billKind: 'ONE_TIME',
      billNumber: '2026-27/000512',
      title: 'Lift repair',
      dueDate: '2027-01-07',
      outstanding: '837.50',
    };
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-dues': () => json({ flats: [flat({ dues: [due] })] }),
    });
    await renderApp(<MyDuesScreen />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByText('2026-27/000512 · Lift repair'));
    expect(mockPush).toHaveBeenCalledWith('/my-bills/b9');
    expect(screen.getByText('07-Jan-2027')).toBeTruthy();
  });

  it('a tenant has no advance and no opening line, and "No dues" shows when nothing is open', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-dues': () =>
        json({
          flats: [
            flat({
              relation: 'TENANT',
              advance: null,
              openingDues: null,
              dues: [],
              totalDues: '0.00',
              overdueAmount: '0.00',
            }),
          ],
        }),
    });
    await renderApp(<MyDuesScreen />, { fetch: s.fetch });
    expect(await screen.findByTestId('my-no-dues')).toBeTruthy();
    expect(screen.queryByText('Paid in advance')).toBeNull();
    expect(screen.queryByText('Dues from before the bills started')).toBeNull();
  });
});

describe('My payments and the receipt PDF on the phone', () => {
  it('lists my payments and opens one', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-payments': () =>
        json({
          items: [payment()],
          page: 0,
          size: 20,
          totalItems: 1,
          flats: [{ flatId: 'f1', label: 'BL-101', relation: 'OWNER' }],
        }),
    });
    await renderApp(<MyPaymentsScreen />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('payment-p1'));
    expect(mockPush).toHaveBeenCalledWith('/my-payments/p1');
  });

  it('downloads the receipt from the own address and hands it to the share sheet', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-payments/p1': () => json(payment({ currentUse: undefined })),
      'GET /api/v1/my-payments/p1/receipt': () =>
        new Response(new Blob(['%PDF-1.7']), {
          headers: {
            'content-type': 'application/pdf',
            'content-disposition': 'attachment; filename="Receipt-R-2026-27-000001.pdf"',
          },
        }),
    });
    await renderApp(<PaymentScreen id="p1" scope="own" />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('download-receipt'));
    await waitFor(() => expect(mockShare).toHaveBeenCalled());
    expect((mockShare.mock.calls[0] as unknown as [{ fileName: string }])[0].fileName).toBe(
      'Receipt-R-2026-27-000001.pdf',
    );
    expect(screen.queryByTestId('current-use')).toBeNull();
  });

  it('says in words when the PDF cannot be made', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-payments/p1': () => json(payment()),
      'GET /api/v1/my-payments/p1/receipt': () =>
        json({ status: 500, code: 'DOCUMENT_FAILED', title: 'x', type: 'urn:test' }, 500),
    });
    await renderApp(<PaymentScreen id="p1" scope="own" />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('download-receipt'));
    expect(await screen.findByTestId('download-receipt-error')).toBeTruthy();
    expect(mockShare).not.toHaveBeenCalled();
  });
});
