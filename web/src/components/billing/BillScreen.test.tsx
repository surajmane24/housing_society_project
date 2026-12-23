import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { vi } from 'vitest';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { bill } from './billTestData';
import { BillScreen } from './BillScreen';
import { CHARGE_ID, oneTimeBill, TITLE } from './chargeTestData';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLING_MANAGE', 'BILLS_VIEW'] };
const committee = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW'] };
const resident = { ...ME, permissions: ['PROFILE_OWN', 'MY_BILLS'] };

describe('one bill (S-25; AC-12.2, 12.3, 13.3)', () => {
  it('shows the letterhead, the facts, the lines as the wireframe, the total and the note with its line breaks', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/bills/b1': () => json(bill()) });
    renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    expect(await screen.findByTestId('bill-number')).toHaveTextContent('2026-27/000001');
    expect(screen.getByTestId('bill-letterhead')).toHaveTextContent('Green Meadows Society');
    expect(screen.getByTestId('bill-letterhead')).toHaveTextContent('12 Lake Road, Pune 411001');
    expect(screen.getByRole('heading', { name: 'Maintenance bill for December 2026' })).toBeInTheDocument();
    expect(screen.getByText('850.00 sq.ft × ₹2.75')).toBeInTheDocument();
    expect(screen.getByText('fixed')).toBeInTheDocument();
    expect(screen.getByText('2 × ₹500.00')).toBeInTheDocument();
    expect(screen.getByTestId('bill-total')).toHaveTextContent('₹3,837.50');
    const note = screen.getByTestId('bill-note');
    expect(note).toHaveTextContent('Pay by the due date.');
    expect(note.className).toContain('whitespace-pre-line');
    expect(screen.getByText('850.00 sq.ft (Carpet area)')).toBeInTheDocument();
  });

  it('prints through the browser, and the buttons are marked so the print page hides them', async () => {
    const print = vi.spyOn(window, 'print').mockImplementation(() => undefined);
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/bills/b1': () => json(bill()) });
    renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    const button = await screen.findByRole('button', { name: 'Print' });
    expect(button.closest('[data-print-hide]')).not.toBeNull();
    await userEvent.click(button);
    expect(print).toHaveBeenCalledTimes(1);
    print.mockRestore();
  });

  it('a cancelled bill shows the reason, who and when, and has no cancel button', async () => {
    const cancelled = bill({
      status: 'CANCELLED',
      cancelReason: 'Wrong rates',
      cancelledByName: 'Asha Patil',
      cancelledAt: '2026-12-05T04:30:00Z',
    });
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/bills/b1': () => json(cancelled) });
    renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    expect(await screen.findByText('This bill is cancelled')).toBeInTheDocument();
    expect(screen.getByText(/Wrong rates/)).toBeInTheDocument();
    expect(screen.getByText(/Asha Patil, 05-Dec-2026/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Cancel bill' })).not.toBeInTheDocument();
  });

  it('cancels with a reason of 5 characters or more and the version it saw', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/bills/b1': () => json(bill()),
      'POST /api/v1/bills/b1/cancel': () => json(bill({ status: 'CANCELLED' })),
    });
    renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Cancel bill' }));
    const dialog = await screen.findByRole('alertdialog');
    await userEvent.type(within(dialog).getByLabelText(/Reason/), 'abc');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Cancel the bill' }));
    expect(await within(dialog).findByText('This text is too long or too short')).toBeInTheDocument();
    expect(s.count('POST /api/v1/bills/b1/cancel')).toBe(0);
    await userEvent.type(within(dialog).getByLabelText(/Reason/), 'de');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Cancel the bill' }));
    await screen.findByRole('button', { name: 'Print' });
    expect(s.calls.find((c) => c.key === 'POST /api/v1/bills/b1/cancel')!.body).toEqual({
      reason: 'abcde',
      version: 2,
    });
  });

  it('a committee member without BILLING_MANAGE has no cancel button', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(committee), 'GET /api/v1/bills/b1': () => json(bill()) });
    renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    await screen.findByTestId('bill-number');
    expect(screen.queryByRole('button', { name: 'Cancel bill' })).not.toBeInTheDocument();
  });

  it('a resident reads the same bill from My bills, with no cancel button and a way back to My bills', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(resident), 'GET /api/v1/my-bills/b1': () => json(bill()) });
    renderApp(<BillScreen id="b1" mode="mine" />, { fetch: s.fetch });
    expect(await screen.findByTestId('bill-number')).toHaveTextContent('2026-27/000001');
    expect(screen.queryByRole('button', { name: 'Cancel bill' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Back to my bills' })).toHaveAttribute('href', '/my-bills');
    expect(s.count('GET /api/v1/bills/b1')).toBe(0);
  });

  it('says so when the bill does not exist (another flat, another society)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills/x': () => problem(404, 'NOT_FOUND'),
    });
    renderApp(<BillScreen id="x" mode="mine" />, { fetch: s.fetch });
    expect(await screen.findByText('This bill does not exist.')).toBeInTheDocument();
  });

  it('an owner who is not recorded shows the words, and a long head name wraps', async () => {
    const long = 'Parking '.repeat(3) + 'X'.repeat(80);
    const b = bill({
      billedTo: [],
      lines: [{ lineNo: 1, headName: long, method: 'FIXED_PER_FLAT', amount: '10.00' }],
      total: '10.00',
    });
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/bills/b1': () => json(b) });
    renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    expect(await screen.findByText('Owner not recorded')).toBeInTheDocument();
    expect(screen.getByText(long).className).toContain('[overflow-wrap:anywhere]');
  });

  it('shows what is paid on the bill: each receipt for the committee, one sum for a resident (F-005 AC-7.2, 7.3)', async () => {
    const withMoney = bill({
      settlement: {
        paymentStatus: 'PARTLY_PAID',
        overdue: false,
        outstanding: '337.50',
        allocations: [
          {
            source: 'PAYMENT',
            paymentId: 'p1',
            receiptNumber: 'R/2026-27/000001',
            receivedOn: '2026-12-10',
            amount: '2000.00',
          },
        ],
      },
    });
    const s = fakeServer({
      'GET /api/v1/me': () => json({ ...admin, permissions: [...admin.permissions, 'DUES_VIEW'] }),
      'GET /api/v1/bills/b1': () => json(withMoney),
    });
    const first = renderApp(<BillScreen id="b1" />, { fetch: s.fetch });
    const block = await screen.findByTestId('bill-settlement');
    expect(block).toHaveTextContent('Partly paid');
    expect(block).toHaveTextContent('Unpaid: ₹337.50');
    expect(block).toHaveTextContent('Paid by receipt R/2026-27/000001 on 10-Dec-2026: ₹2,000.00');
    expect(screen.getByRole('link', { name: 'R/2026-27/000001' })).toHaveAttribute('href', '/payments/p1');
    expect(screen.getByRole('link', { name: 'Open the account of this flat' })).toHaveAttribute('href', '/dues/f1');
    first.unmount();
    const mine = bill({
      settlement: {
        paymentStatus: 'PARTLY_PAID',
        overdue: true,
        outstanding: '337.50',
        allocations: [],
        earlierPayments: '2000.00',
      },
    });
    const r = fakeServer({ 'GET /api/v1/me': () => json(resident), 'GET /api/v1/my-bills/b1': () => json(mine) });
    renderApp(<BillScreen id="b1" mode="mine" />, { fetch: r.fetch });
    const sum = await screen.findByTestId('bill-settlement');
    expect(sum).toHaveTextContent('Partly paid · Overdue'); // both: the status and Overdue (AC-7.1)
    expect(sum).toHaveTextContent('Paid so far: ₹2,000.00');
    expect(screen.queryByRole('link', { name: 'Open the account of this flat' })).not.toBeInTheDocument();
  });

  it('a resident gets "Download PDF" from his own address and a payment link to My payments (F-005 AC-14.1)', async () => {
    const mine = bill({
      settlement: {
        paymentStatus: 'PAID',
        overdue: false,
        outstanding: '0.00',
        allocations: [
          {
            source: 'PAYMENT',
            paymentId: 'p9',
            receiptNumber: 'R/2026-27/000009',
            receivedOn: '2027-02-02',
            amount: '10.00',
          },
        ],
      },
    });
    const pdf = vi.fn(
      () =>
        new Response(new Blob(['%PDF-1.7']), {
          headers: { 'content-type': 'application/pdf', 'content-disposition': 'attachment; filename="Bill-1.pdf"' },
        }),
    );
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills/b1': () => json(mine),
      'GET /api/v1/my-bills/b1/pdf': pdf,
    });
    Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:y'), revokeObjectURL: vi.fn() });
    renderApp(<BillScreen id="b1" mode="mine" />, { fetch: s.fetch });
    expect(await screen.findByRole('link', { name: 'R/2026-27/000009' })).toHaveAttribute('href', '/my-payments/p9');
    await userEvent.click(screen.getByRole('button', { name: 'Download PDF' }));
    await vi.waitFor(() => expect(pdf).toHaveBeenCalled());
    expect(s.count('GET /api/v1/bills/b1/pdf')).toBe(0);
  });
});

describe('a one-time bill (F-006 AC-4.4, 5.1, 5.7, 6.4)', () => {
  const open = (extra: Record<string, unknown> = {}, me: object = admin) => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(me),
      'GET /api/v1/bills/b9': () => json(oneTimeBill({ oneTimeChargeId: CHARGE_ID, ...extra })),
      'GET /api/v1/my-bills/b9': () => json(oneTimeBill(extra)),
      'POST /api/v1/bills/b9/cancel': () => json(oneTimeBill({ status: 'CANCELLED' })),
    });
    renderApp(<BillScreen id="b9" mode={me === resident ? 'mine' : 'committee'} />, { fetch: s.fetch });
    return s;
  };

  it('names the kind and the category, the title and the charge date; no month; the committee can open the charge', async () => {
    open();
    expect(
      await screen.findByRole('heading', { level: 1, name: 'One-time charge · Repairs and works' }),
    ).toBeInTheDocument();
    expect(screen.getByTestId('bill-title')).toHaveTextContent(TITLE);
    expect(screen.getByText('Charge date')).toBeInTheDocument();
    expect(screen.queryByText('Bill date')).not.toBeInTheDocument();
    expect(screen.getByText('23-Dec-2026')).toBeInTheDocument();
    expect(screen.getByTestId('bill-description')).toHaveTextContent('As decided in the <i>SGM</i>');
    expect(screen.getByText('fixed')).toBeInTheDocument();
    expect(screen.getByTestId('bill-total')).toHaveTextContent('₹10,000.00');
    expect(screen.getByTestId('bill-note')).toHaveTextContent('Pay by the due date.');
    expect(document.body).not.toHaveTextContent(/Maintenance bill|December 2026/);
    expect(screen.getByRole('link', { name: 'Open the one-time charge' })).toHaveAttribute(
      'href',
      `/billing/charges/${CHARGE_ID}`,
    );
  });

  it('a resident sees the same bill without a way to the charge or to cancel', async () => {
    open({}, resident);
    expect(await screen.findByTestId('bill-title')).toHaveTextContent(TITLE);
    expect(screen.queryByRole('link', { name: 'Open the one-time charge' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Cancel bill' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Download/ })).toBeInTheDocument();
  });

  it('the cancel dialog says how to correct it and which bill holds its late fee', async () => {
    const s = open({ lateFeesElsewhere: [{ billNumber: '2026-27/000700', amount: '78.90' }] });
    await userEvent.click(await screen.findByRole('button', { name: 'Cancel bill' }));
    const dialog = await screen.findByRole('alertdialog');
    expect(dialog).toHaveTextContent('To correct it, issue a new one-time charge.');
    expect(within(dialog).getByTestId('late-fee-elsewhere')).toHaveTextContent('2026-27/000700 (₹78.90)');
    await userEvent.type(within(dialog).getByLabelText(/Reason/), 'Wrong flat');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Cancel the bill' }));
    await vi.waitFor(() => expect(s.count('POST /api/v1/bills/b9/cancel')).toBe(1));
  });
});
