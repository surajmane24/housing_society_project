import { todayIst } from '@hsp/shared/format';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { StrictMode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import Page from '@/app/(app)/dues/[flatId]/pay/page';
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
  // the primary owner is put in the field when the account arrives (AC-3.1); the person may change it
  await screen.findByTestId('form-dues');
  await userEvent.clear(screen.getByLabelText('Received from'));
  await userEvent.type(screen.getByLabelText('Received from'), 'Asha Rao');
}

describe('record a payment (S-29; AC-3.1 to 3.8, 12.5)', () => {
  it('shows the dues of the flat and the primary owner before any amount is typed (AC-3.1)', async () => {
    const s = server();
    renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    const box = await screen.findByTestId('form-dues');
    expect(screen.getByTestId('form-total-dues')).toHaveTextContent('₹2,337.50');
    expect(screen.getByTestId('form-advance')).toHaveTextContent('₹0.00');
    // the open bill with its due date and what is outstanding
    expect(box).toHaveTextContent('01-Dec-2026');
    expect(box).toHaveTextContent('₹2,337.50');
    expect(screen.getByLabelText('Amount')).toHaveValue('');
    expect(screen.getByLabelText('Received from')).toHaveValue('Asha Rao');
    expect(s.count('POST /api/v1/payments/preview')).toBe(0);
  });

  it('leaves "Received from" empty when the flat has no owner, and shows the advance and opening dues', async () => {
    const s = server({
      'GET /api/v1/flat-accounts/f1': () =>
        json(
          account({
            primaryOwnerName: undefined,
            totalDues: '1000.00',
            advance: '250.00',
            dues: [{ kind: 'OPENING', duesBefore: '2026-11-30', outstanding: '1000.00', overdue: false }],
          }),
        ),
    });
    renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    const box = await screen.findByTestId('form-dues');
    expect(screen.getByLabelText('Received from')).toHaveValue('');
    expect(screen.getByTestId('form-advance')).toHaveTextContent('₹250.00');
    expect(box).toHaveTextContent('Dues before 30-Nov-2026');
  });

  it('a late answer of the account does not overwrite what was typed in "Received from"', async () => {
    let release: () => void = () => undefined;
    const gate = new Promise<void>((resolve) => (release = resolve));
    const s = server({
      'GET /api/v1/flat-accounts/f1': (() => gate.then(() => json(account()))) as unknown as (r: Request) => Response,
    });
    renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await userEvent.type(await screen.findByLabelText('Received from'), 'Mr Shah');
    release();
    await screen.findByTestId('form-dues');
    expect(screen.getByLabelText('Received from')).toHaveValue('Mr Shah');
  });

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

  it('says for each due in the preview whether it is paid in full or what is left (AC-3.2)', async () => {
    const s = server({
      'POST /api/v1/payments/preview': () =>
        json({
          allocations: [
            allocation({ outstandingAfter: '0.00', amount: '1500.00' }),
            allocation({ amount: '500.00', outstandingAfter: '3337.50' }),
          ],
          advance: '0.00',
          duesAfter: '3337.50',
        }),
    });
    renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await userEvent.type(await screen.findByLabelText('Amount'), '2000');
    const left = await screen.findAllByTestId('allocation-left');
    expect(left.map((n) => n.textContent)).toEqual(['(in full)', '(₹3,337.50 left)']);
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
    // AC-3.3: the result offers "Download receipt"
    expect(screen.getByRole('button', { name: 'Download receipt' })).toBeInTheDocument();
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

  describe('opened for a cheque of a bank statement (F-012.1 AC-6.5, A-12)', () => {
    const KEY = 'hsp.paymentForm';
    const good = { amount: '3500.00', receivedOn: '2026-12-07', mode: 'CHEQUE', chequeNumber: '004512' };
    const leave = (entry: unknown) =>
      window.sessionStorage.setItem(KEY, typeof entry === 'string' ? entry : JSON.stringify(entry));
    const openForm = async (props: { strict?: boolean } = {}) => {
      const s = server();
      const form = <RecordPaymentScreen flatId="f1" />;
      renderApp(props.strict ? <StrictMode>{form}</StrictMode> : form, { fetch: s.fetch });
      await screen.findByTestId('form-dues');
      return s;
    };
    const expectEmpty = () => {
      expect(screen.getByLabelText('Amount')).toHaveValue('');
      expect(screen.getByLabelText('Mode')).toHaveValue('UPI');
      expect(screen.getByLabelText('Received on')).toHaveValue(todayIst());
      expect(screen.queryByRole('alert')).toBeNull();
    };
    afterEach(() => {
      vi.restoreAllMocks();
      window.sessionStorage.clear();
      window.history.replaceState(null, '', '/');
    });

    // React runs an effect twice in development: the entry is read once and the form keeps it
    it.each([false, true])(
      'it is filled, the entry is gone, the cheque date is left to the person, and nothing is saved (strict: %s)',
      async (strict) => {
        leave({ flatId: 'f1', ...good });
        const s = await openForm({ strict });
        expect(screen.getByLabelText('Amount')).toHaveValue('3500.00');
        expect(screen.getByLabelText('Received on')).toHaveValue('2026-12-07');
        expect(screen.getByLabelText('Mode')).toHaveValue('CHEQUE');
        expect(screen.getByLabelText(/Cheque number/)).toHaveValue('004512');
        expect(screen.getByLabelText('Cheque date')).toHaveValue('');
        expect(screen.getByLabelText('Received from')).toHaveValue('Asha Rao');
        expect(window.sessionStorage.length).toBe(0);
        await userEvent.click(screen.getByRole('button', { name: 'Record payment' }));
        expect(keys(s)).toEqual([]);
      },
    );

    it('an entry for another flat fills nothing and is gone', async () => {
      leave({ flatId: 'f2', ...good });
      await openForm();
      expectEmpty();
      expect(window.sessionStorage.length).toBe(0);
    });

    it.each(['not json', 'null', '[]', '"text"', '{}'])('the entry %s fills nothing and is gone', async (entry) => {
      leave(entry);
      await openForm();
      expectEmpty();
      expect(window.sessionStorage.length).toBe(0);
    });

    it.each(['1e2', '-5.00', '5', '5.001', '05.00', '999999999.00', '', 'all', '<b>', 3500])(
      'the amount %s is left out, the other values stay',
      async (amount) => {
        leave({ flatId: 'f1', ...good, amount });
        await openForm();
        expect(screen.getByLabelText('Amount')).toHaveValue('');
        expect(screen.getByLabelText(/Cheque number/)).toHaveValue('004512');
      },
    );

    it('no other way of paying, day or number, and no other field', async () => {
      leave({
        flatId: 'f1',
        mode: 'all',
        receivedOn: '2026-02-30',
        chequeNumber: '12 34',
        receivedFrom: 'X',
        remark: 'Y',
      });
      await openForm();
      expectEmpty();
      expect(screen.getByLabelText('Received from')).toHaveValue('Asha Rao');
      expect(screen.getByLabelText(/Remark/)).toHaveValue('');
      await userEvent.selectOptions(screen.getByLabelText('Mode'), 'CHEQUE');
      expect(screen.getByLabelText(/Cheque number/)).toHaveValue('');
    });

    it('no address fills it', async () => {
      window.history.replaceState(null, '', `/dues/f1/pay?${new URLSearchParams(good).toString()}`);
      await openForm();
      expectEmpty();
      // and the page hands nothing of its address to the form
      const page = await Page({
        params: Promise.resolve({ flatId: 'f1' }),
        searchParams: Promise.resolve(good),
      } as never);
      expect(page.props.children.props).toEqual({ flatId: 'f1' });
    });

    it('without a store in the browser the form opens empty', async () => {
      vi.spyOn(window, 'sessionStorage', 'get').mockImplementation(() => {
        throw new DOMException('denied', 'SecurityError');
      });
      await openForm();
      expectEmpty();
    });
  });
});
