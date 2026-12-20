import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { account, allocation, payment } from './paymentTestData';
import { RecordPaymentScreen } from './RecordPaymentScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'PAYMENTS_MANAGE', 'DUES_VIEW'] };
const preview = { allocations: [allocation()], advance: '0.00', duesAfter: '337.50' };
const server = (extra: Record<string, (r: Request) => Response> = {}) =>
  fakeServer({
    'GET /api/v1/me': () => json(admin),
    'GET /api/v1/flat-accounts/f1': () => json(account()),
    'POST /api/v1/payments/preview': () => json(preview),
    ...extra,
  });
const keys = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .filter(([r]) => r.method === 'POST' && new URL(r.url).pathname === '/api/v1/payments')
    .map(([r]) => r.headers.get('Idempotency-Key'));

async function fill(amount = '2000', reference = 'abc123456') {
  await userEvent.type(await screen.findByLabelText('Amount'), amount);
  await userEvent.type(screen.getByLabelText(/Reference/), reference);
  await userEvent.type(screen.getByLabelText('Received from'), 'Asha Rao');
}

describe('record a payment (S-29; AC-3.1 to 3.8, 12.5)', () => {
  it('asks for the preview after the amount is typed and shows which dues it pays and what is left', async () => {
    const s = server();
    renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await userEvent.type(await screen.findByLabelText('Amount'), '2000');
    expect(await screen.findByTestId('preview-dues-after')).toHaveTextContent('Dues after this payment: ₹337.50');
    expect(screen.getByTestId('preview-advance')).toHaveTextContent('Advance after this payment: ₹0.00');
    expect(s.calls.filter((c) => c.key === 'POST /api/v1/payments/preview').at(-1)!.body).toEqual({
      flatId: 'f1',
      amount: '2000',
    });
    expect(await screen.findByText('Record a payment for flat BL-101')).toBeInTheDocument();
  });

  it('shows every field error at once and sends nothing', async () => {
    const s = server();
    renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Record payment' }));
    expect(await screen.findAllByRole('alert')).not.toHaveLength(0);
    expect(s.count('POST /api/v1/payments')).toBe(0);
  });

  it('saves with one key, shows the receipt and the real allocation, and a new key for "Record another"', async () => {
    const s = server({
      'POST /api/v1/payments': () =>
        json(
          { payment: payment(), lateFeeHints: [{ billId: 'b1', billNumber: '2026-27/000001', amount: '50.00' }] },
          201,
        ),
    });
    renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await fill();
    await userEvent.click(screen.getByRole('button', { name: 'Record payment' }));
    expect(await screen.findByTestId('saved-receipt')).toHaveTextContent('Receipt R/2026-27/000001');
    expect(screen.getByTestId('saved-allocations')).toBeInTheDocument();
    expect(screen.getByText(/late fee of ₹50.00/)).toBeInTheDocument();
    const body = s.calls.find((c) => c.key === 'POST /api/v1/payments')!.body as Record<string, unknown>;
    expect(body).toMatchObject({
      flatId: 'f1',
      amount: '2000',
      mode: 'UPI',
      reference: 'ABC123456',
      receivedFrom: 'Asha Rao',
      confirmDuplicateReference: false,
    });
    const first = keys(s)[0]!;
    expect(first).toMatch(/^[0-9a-f-]{36}$/);
    await userEvent.click(screen.getByRole('button', { name: 'Record another payment' }));
    await fill('100', 'xyz987654');
    await userEvent.click(screen.getByRole('button', { name: 'Record payment' }));
    await screen.findByTestId('saved-receipt');
    expect(keys(s)[1]).not.toBe(first);
  });

  it('a failed save keeps every value and the same key for the next try', async () => {
    let n = 0;
    const s = server({
      'POST /api/v1/payments': () => (++n === 1 ? problem(500, 'INTERNAL_ERROR') : json({ payment: payment() }, 201)),
    });
    renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await fill();
    await userEvent.click(screen.getByRole('button', { name: 'Record payment' }));
    await screen.findByRole('alert');
    expect(screen.getByLabelText('Amount')).toHaveValue('2000');
    expect(screen.getByLabelText('Received from')).toHaveValue('Asha Rao');
    await userEvent.click(screen.getByRole('button', { name: 'Record payment' }));
    await screen.findByTestId('saved-receipt');
    const k = keys(s);
    expect(k).toHaveLength(2);
    expect(k[0]).toBe(k[1]);
  });

  it('a used reference asks first, then sends the same key with the confirmation', async () => {
    let n = 0;
    const s = server({
      'POST /api/v1/payments': () =>
        ++n === 1
          ? problem(409, 'PAYMENT_REFERENCE_USED', { receiptNumber: 'R/2026-27/000009', flatLabel: 'BL-102' })
          : json({ payment: payment() }, 201),
    });
    renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await fill();
    await userEvent.click(screen.getByRole('button', { name: 'Record payment' }));
    expect(await screen.findByRole('alertdialog')).toHaveTextContent('R/2026-27/000009');
    await userEvent.click(screen.getByRole('button', { name: 'Record it anyway' }));
    await screen.findByTestId('saved-receipt');
    const posts = s.calls
      .filter((c) => c.key === 'POST /api/v1/payments')
      .map((c) => c.body as Record<string, unknown>);
    expect(posts.map((p) => p.confirmDuplicateReference)).toEqual([false, true]);
    expect(new Set(keys(s)).size).toBe(1);
  });

  it('shows the fields of the cheque mode only for a cheque, and says when the preview fails', async () => {
    const s = server({ 'POST /api/v1/payments/preview': () => problem(500, 'INTERNAL_ERROR') });
    renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    expect(screen.queryByLabelText(/Cheque number/)).not.toBeInTheDocument();
    await userEvent.selectOptions(await screen.findByLabelText('Mode'), 'CHEQUE');
    expect(screen.getByLabelText(/Cheque number/)).toBeInTheDocument();
    expect(screen.queryByLabelText(/Reference/)).not.toBeInTheDocument();
    await userEvent.type(screen.getByLabelText('Amount'), '10');
    expect(await screen.findByText(/preview could not be loaded/)).toBeInTheDocument();
  });
});
