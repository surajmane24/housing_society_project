import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { allocation, payment } from './paymentTestData';
import { PaymentScreen } from './PaymentScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'PAYMENTS_MANAGE', 'DUES_VIEW'] };
const viewer = { ...ME, permissions: ['PROFILE_OWN', 'DUES_VIEW'] };

describe('one payment (S-31; AC-3.3, 5.1 to 5.5, 6.3)', () => {
  it('shows the receipt facts and the two lists, one of them what the money pays now', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/payments/p1': () => json(payment()) });
    renderApp(<PaymentScreen id="p1" />, { fetch: s.fetch });
    expect(await screen.findByTestId('receipt-title')).toHaveTextContent('Receipt R/2026-27/000001');
    expect(screen.getByTestId('payment-amount')).toHaveTextContent('₹2,500.00');
    expect(screen.getByTestId('receipt-allocations')).toHaveTextContent('2026-27/000001');
    expect(screen.getByTestId('current-use')).toBeInTheDocument();
    expect(screen.getByText('On this receipt')).toBeInTheDocument();
    expect(screen.getByText('Where the money is now')).toBeInTheDocument();
  });

  it('a row that settled a one-time bill shows its number and title (F-006 AC-3.8)', async () => {
    const row = allocation({
      billNumber: '2026-27/000512',
      billKind: 'ONE_TIME',
      billingMonth: undefined,
      title: 'Lift <b>repair</b>',
    });
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/payments/p1': () => json(payment({ receiptAllocations: [allocation(), row], currentUse: [row] })),
    });
    renderApp(<PaymentScreen id="p1" />, { fetch: s.fetch });
    const list = await screen.findByTestId('receipt-allocations');
    expect(list).toHaveTextContent('2026-27/000512 · Lift <b>repair</b>');
    expect(list).toHaveTextContent('2026-27/000001 · December 2026');
  });

  it('a resident view shows the folded OTHER row as "Other dues of the flat", with no bill number and no "left" text (ruling 2)', async () => {
    const folded = payment({
      currentUse: null,
      receiptAllocations: [{ kind: 'OTHER', amount: '6000.00' }],
    });
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/payments/p1': () => json(folded) });
    renderApp(<PaymentScreen id="p1" />, { fetch: s.fetch });
    const list = await screen.findByTestId('receipt-allocations');
    expect(list).toHaveTextContent('Other dues of the flat');
    expect(list).toHaveTextContent('₹6,000.00');
    expect(list).not.toHaveTextContent('Advance');
    expect(screen.queryByTestId('allocation-left')).not.toBeInTheDocument();
  });

  it('reverses with a kind, a reason and the version it saw', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/payments/p1': () => json(payment()),
      'POST /api/v1/payments/p1/reverse': () => json(payment({ status: 'REVERSED', currentUse: [] })),
    });
    renderApp(<PaymentScreen id="p1" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Reverse this payment' }));
    const dialog = await screen.findByRole('alertdialog');
    expect(dialog).toHaveTextContent('These dues open again: 2026-27/000001');
    await userEvent.selectOptions(within(dialog).getByLabelText('Why is it reversed?'), 'ENTERED_BY_MISTAKE');
    await userEvent.type(within(dialog).getByLabelText(/Reason/), 'abc');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Reverse payment' }));
    expect(await within(dialog).findByText('This text is too long or too short')).toBeInTheDocument();
    expect(s.count('POST /api/v1/payments/p1/reverse')).toBe(0);
    await userEvent.type(within(dialog).getByLabelText(/Reason/), 'de');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Reverse payment' }));
    await screen.findByTestId('receipt-title');
    expect(s.calls.find((c) => c.key === 'POST /api/v1/payments/p1/reverse')!.body).toEqual({
      kind: 'ENTERED_BY_MISTAKE',
      reason: 'abcde',
      version: 0,
    });
  });

  it('a reversed payment shows who, when and why, keeps the receipt list, and has no reverse button', async () => {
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
    renderApp(<PaymentScreen id="p1" />, { fetch: s.fetch });
    expect(await screen.findByText(/reversed on 21-Dec-2026/i)).toBeInTheDocument();
    expect(screen.getByText('Reason: Cheque bounced')).toBeInTheDocument();
    expect(screen.getByTestId('current-use-empty')).toBeInTheDocument();
    expect(screen.getByTestId('receipt-allocations')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Reverse this payment' })).not.toBeInTheDocument();
  });

  it('a person who may only view has no reverse button; an unknown payment is said so', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/payments/p1': () => json(payment()),
      'GET /api/v1/payments/x': () => problem(404, 'NOT_FOUND'),
    });
    const first = renderApp(<PaymentScreen id="p1" />, { fetch: s.fetch });
    await screen.findByTestId('receipt-title');
    expect(screen.queryByRole('button', { name: 'Reverse this payment' })).not.toBeInTheDocument();
    first.unmount();
    renderApp(<PaymentScreen id="x" />, { fetch: s.fetch });
    expect(await screen.findByRole('alert')).toBeInTheDocument();
  });

  const ORIGIN = 'GET /api/v1/bank-statement-lines/by-payment/p1';
  const origin = {
    statementId: 's1',
    lineId: 'l1',
    bankAccountName: 'Current account',
    last4: '4321',
    date: '2026-12-03',
  };
  it('a payment of a bank statement leads back to its statement (F-012.1 AC-7.7)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/payments/p1': () => json(payment()),
      [ORIGIN]: () => json(origin),
    });
    renderApp(<PaymentScreen id="p1" />, { fetch: s.fetch });
    const line = await screen.findByTestId('payment-origin');
    expect(line).toHaveTextContent('Current account ··4321');
    expect(line).toHaveTextContent('03-Dec-2026');
    expect(within(line).getByRole('link')).toHaveAttribute('href', '/bank-statements/s1');
  });
  it('a typed payment says nothing about a statement', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/payments/p1': () => json(payment()),
      [ORIGIN]: () => problem(404, 'NOT_FOUND'),
    });
    renderApp(<PaymentScreen id="p1" />, { fetch: s.fetch });
    await screen.findByTestId('receipt-title');
    await vi.waitFor(() => expect(s.count(ORIGIN)).toBe(1));
    expect(screen.queryByTestId('payment-origin')).toBeNull();
    expect(screen.queryByRole('alert')).toBeNull();
  });
  it('nobody else even asks: not a viewer, not a resident (F-012.1 AC-11.2)', async () => {
    for (const [me, scope] of [
      [viewer, 'all'],
      [admin, 'own'],
    ] as const) {
      const s = fakeServer({
        'GET /api/v1/me': () => json(me),
        'GET /api/v1/payments/p1': () => json(payment()),
        'GET /api/v1/my-payments/p1': () => json(payment()),
        [ORIGIN]: () => json(origin),
      });
      const { unmount } = renderApp(<PaymentScreen id="p1" scope={scope} />, { fetch: s.fetch });
      await screen.findByTestId('receipt-title');
      expect(s.count(ORIGIN)).toBe(0);
      unmount();
    }
  });
});
