import { fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME, problem } from '@/test/server';
import { bill, oneTimeBill, TITLE } from './billTestData';
import { BillScreen } from './BillScreen';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush, replace: jest.fn() }) }));

const viewer = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'BILLS_VIEW'] };
const resident = { ...ME, roles: ['OWNER'], permissions: ['PROFILE_OWN', 'SESSION_OWN', 'MY_BILLS'] };

describe('one bill on the phone (S-25; AC-12.2, 13.3)', () => {
  it('a Treasurer or Society Admin (DUES_VIEW) can go to the account of the flat (AC-6.4)', async () => {
    mockPush.mockClear();
    const treasurer = { ...viewer, permissions: [...viewer.permissions, 'DUES_VIEW'] };
    const s = fakeServer({ 'GET /api/v1/me': () => json(treasurer), 'GET /api/v1/bills/b1': () => json(bill()) });
    await renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('bill-account'));
    expect(mockPush).toHaveBeenCalledWith('/dues/f1');
  });

  it('the settlement shows the payment status and Overdue next to it, never instead of it (AC-7.1)', async () => {
    const settlement = {
      paymentStatus: 'PARTLY_PAID',
      overdue: true,
      outstanding: '337.50',
      allocations: [],
      earlierPayments: '2000.00',
    };
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/bills/b1': () => json(bill({ settlement })),
    });
    await renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    const box = await screen.findByTestId('bill-settlement');
    expect(within(box).getByText(/Partly paid · Overdue/)).toBeTruthy();
  });

  it('a resident has no link to the account of the flat (AC-6.4)', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(resident), 'GET /api/v1/my-bills/b1': () => json(bill()) });
    await renderApp(<BillScreen id="b1" mode="mine" />, { fetch: s.fetch });
    await screen.findByTestId('bill-total');
    expect(screen.queryByTestId('bill-account')).toBeNull();
  });

  it('shows the letterhead, the facts, each line with how it was worked out, the total and the note', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(viewer), 'GET /api/v1/bills/b1': () => json(bill()) });
    await renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    expect((await screen.findByTestId('bill-society')).props.children).toBe('Green Meadows Society');
    expect(screen.getByText('Maintenance bill for December 2026')).toBeTruthy();
    expect(screen.getByText('850.00 sq.ft × ₹2.75')).toBeTruthy();
    expect(screen.getByText('fixed')).toBeTruthy();
    expect(screen.getByText('2 × ₹500.00')).toBeTruthy();
    expect(screen.getByTestId('bill-total').props.children).toBe('₹3,837.50');
    expect(screen.getByTestId('bill-note').props.children).toBe('Pay by the due date.\nThank you.');
    expect(screen.getByText('850.00 sq.ft (Carpet area)')).toBeTruthy();
    expect(screen.queryByLabelText('Cancel bill')).toBeNull();
    expect(screen.queryByLabelText('Print')).toBeNull();
  });

  it('a cancelled bill says so with the reason, who and when', async () => {
    const cancelled = bill({
      status: 'CANCELLED',
      cancelReason: 'Wrong rates',
      cancelledByName: 'Asha Patil',
      cancelledAt: '2026-12-05T04:30:00Z',
    });
    const s = fakeServer({ 'GET /api/v1/me': () => json(viewer), 'GET /api/v1/bills/b1': () => json(cancelled) });
    await renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    await screen.findByTestId('bill-total');
    expect(screen.getByTestId('bill-status').props.children).toBe('Cancelled');
    expect(screen.getByText(/Reason: Wrong rates/)).toBeTruthy();
    expect(screen.getByText(/Cancelled by: Asha Patil, 05-Dec-2026/)).toBeTruthy();
  });

  it('a long head name stays inside its row and can shrink (DC-8), and the amount stays', async () => {
    const long = 'Parking'.repeat(12);
    const b = bill({
      lines: [{ lineNo: 1, headName: long, method: 'FIXED_PER_FLAT', amount: '10.00' }],
      total: '10.00',
    });
    const s = fakeServer({ 'GET /api/v1/me': () => json(viewer), 'GET /api/v1/bills/b1': () => json(b) });
    await renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    const name = await screen.findByText(long);
    expect(name.props.style).toEqual(expect.objectContaining({ flexShrink: 1, minWidth: 0 }));
    expect(screen.getAllByText('₹10.00').length).toBeGreaterThan(0);
  });

  it('a resident reads the bill through My bills, nothing else', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(resident), 'GET /api/v1/my-bills/b1': () => json(bill()) });
    await renderApp(<BillScreen id="b1" mode="mine" />, { fetch: s.fetch });
    await screen.findByTestId('bill-total');
    expect(s.count('GET /api/v1/bills/b1')).toBe(0);
  });

  it('says so when the bill does not exist', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills/x': () => problem(404, 'NOT_FOUND'),
    });
    await renderApp(<BillScreen id="x" mode="mine" />, { fetch: s.fetch });
    expect(await screen.findByText('This bill does not exist.')).toBeTruthy();
  });
});

describe('late fee on the bill on the phone (F-005 US-11, US-12)', () => {
  it('shows the late fee line, the rule in words, how it was worked out and a waiver', async () => {
    const withFee = bill({
      total: '3891.12',
      lines: [
        { lineNo: 1, headName: 'Maintenance', method: 'FIXED_PER_FLAT', amount: '3837.50', source: 'CHARGE_HEAD' },
        { lineNo: 2, headName: 'Late fee', source: 'PENALTY', amount: '53.62' },
      ],
      lateFeeRule: { method: 'SIMPLE_INTEREST', rate: '12.00', graceDays: 0 },
      lateFeeItems: [{ billNumber: '2026-27/000001', days: 34, countedTo: '2027-01-19', amount: '37.31' }],
      lateFeeWaiver: {
        amount: '53.62',
        reason: 'Committee decision',
        waivedByName: 'Asha Patil',
        waivedAt: '2027-02-02T05:00:00Z',
      },
    });
    const s = fakeServer({ 'GET /api/v1/me': () => json(viewer), 'GET /api/v1/bills/b1': () => json(withFee) });
    await renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    await screen.findByTestId('bill-line-2');
    expect(screen.getByText('Late fee')).toBeTruthy();
    expect(screen.getByTestId('bill-total').props.children).toBe('₹3,891.12');
    expect(String(screen.getByTestId('late-fee-rule').props.children)).toContain(
      'simple interest 12.00 percent a year',
    );
    expect(screen.getByTestId('late-fee-item-2026-27/000001')).toBeTruthy();
    expect(screen.getByTestId('late-fee-waiver')).toBeTruthy();
    expect(screen.getByText('Late fee waived −₹53.62')).toBeTruthy();
    expect(screen.queryByText('Waive late fee')).toBeNull();
  });
});

describe('earlier dues of the flat on the phone (B-052)', () => {
  const withFee = (items: unknown[], earlierDuesAmount?: string) =>
    bill({
      total: '3891.12',
      lines: [
        { lineNo: 1, headName: 'Maintenance', method: 'FIXED_PER_FLAT', amount: '3837.50', source: 'CHARGE_HEAD' },
        { lineNo: 2, headName: 'Late fee', source: 'PENALTY', amount: '53.62' },
      ],
      lateFeeItems: items,
      earlierDuesAmount,
    });
  const own = { billNumber: '2026-27/000002', days: 15, countedTo: '2027-01-31', amount: '16.31' };

  it.each([
    ['beside a late bill of his own', [own], '37.31', '₹37.31'],
    // this bill has no rule of its own and none of the late bills is his: the box is there because of the sum alone
    ['alone', [], '53.62', '₹53.62'],
  ])('is one row with the amount only, %s', async (_name, items, amount, shown) => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills/b1': () => json(withFee(items, amount)),
    });
    await renderApp(<BillScreen id="b1" mode="mine" />, { fetch: s.fetch });
    const row = await screen.findByTestId('late-fee-earlier');
    expect(within(row).getByText('Earlier dues of the flat')).toBeTruthy();
    expect(within(row).getByText(shown)).toBeTruthy();
    expect(within(row).queryByText(/Days|2026-27/)).toBeNull();
    expect(screen.getByText('How the late fee was worked out')).toBeTruthy();
    expect(screen.queryAllByTestId(/^late-fee-item-/)).toHaveLength(items.length);
  });

  it('is not there when every late bill has its own row', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills/b1': () => json(withFee([own])),
    });
    await renderApp(<BillScreen id="b1" mode="mine" />, { fetch: s.fetch });
    await screen.findByTestId('late-fee-item-2026-27/000002');
    expect(screen.queryByTestId('late-fee-earlier')).toBeNull();
  });
});

const mockShare = jest.fn(async (file: unknown) => file !== undefined);
jest.mock('@/lib/saveOrShareFile', () => ({ saveOrShareFile: (f: unknown) => mockShare(f) }));

describe('bill PDF on the phone (F-005 US-14)', () => {
  it('a resident downloads the bill from the own address and it goes to the share sheet', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills/b1': () => json(bill()),
      'GET /api/v1/my-bills/b1/pdf': () =>
        new Response(new Blob(['%PDF-1.7']), {
          headers: {
            'content-type': 'application/pdf',
            'content-disposition': 'attachment; filename="Bill-2026-27-000001.pdf"',
          },
        }),
    });
    await renderApp(<BillScreen id="b1" mode="mine" />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('download-bill'));
    await waitFor(() => expect(mockShare).toHaveBeenCalled());
    expect((mockShare.mock.calls[0] as unknown as [{ fileName: string }])[0].fileName).toBe('Bill-2026-27-000001.pdf');
    expect(s.count('GET /api/v1/bills/b1/pdf')).toBe(0);
  });
});

describe('a one-time bill on the phone (F-006 AC-4.4, 6.4)', () => {
  it.each([
    ['the committee', viewer, 'committee'],
    ['a resident', resident, 'mine'],
  ] as const)(
    '%s sees kind, category, title, charge date, basis and description, no month and no cancel',
    async (_who, me, mode) => {
      const s = fakeServer({
        'GET /api/v1/me': () => json(me),
        'GET /api/v1/bills/b9': () => json(oneTimeBill()),
        'GET /api/v1/my-bills/b9': () => json(oneTimeBill()),
      });
      await renderApp(<BillScreen id="b9" mode={mode} />, { fetch: s.fetch });
      expect(await screen.findByText('One-time charge · Repairs and works')).toBeTruthy();
      expect(screen.getByText(TITLE)).toBeTruthy();
      expect(screen.getByText('Charge date')).toBeTruthy();
      expect(screen.getByText('23-Dec-2026')).toBeTruthy();
      expect(screen.getByText('850.00 sq.ft × ₹20.00')).toBeTruthy();
      expect(screen.getByTestId('bill-description').props.children).toBe('As decided in the <i>SGM</i>');
      expect(screen.queryByText('Bill date')).toBeNull();
      expect(screen.queryByText(/Maintenance bill/)).toBeNull();
      expect(screen.queryByText('Cancel bill')).toBeNull();
      expect(screen.getByTestId('download-bill')).toBeTruthy();
    },
  );
});
