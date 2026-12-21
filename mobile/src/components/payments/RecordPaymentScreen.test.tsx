import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME, problem } from '@/test/server';
import { account, allocation, payment } from './paymentTestData';
import { RecordPaymentScreen } from './RecordPaymentScreen';

const mockReplace = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ replace: mockReplace, push: jest.fn() }) }));

const admin = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'BILLS_VIEW', 'PAYMENTS_MANAGE', 'DUES_VIEW'] };
const server = (extra: Record<string, (r: Request) => Response> = {}) =>
  fakeServer({
    'GET /api/v1/me': () => json(admin),
    'GET /api/v1/flat-accounts/f1': () => json(account()),
    'POST /api/v1/payments/preview': () => json({ allocations: [allocation()], advance: '0.00', duesAfter: '337.50' }),
    ...extra,
  });
const keys = (s: { fetch: unknown }) =>
  ((s.fetch as jest.Mock).mock.calls as [Request][])
    .filter(([r]) => r.method === 'POST' && new URL(r.url).pathname === '/api/v1/payments')
    .map(([r]) => r.headers.get('Idempotency-Key'));

async function fill(amount = '2000', reference = 'abc123456') {
  await fireEvent.changeText(await screen.findByTestId('pay-amount'), amount);
  await fireEvent.changeText(screen.getByTestId('pay-reference'), reference);
  await fireEvent.changeText(screen.getByTestId('pay-from'), 'Asha Rao');
}

beforeEach(() => mockReplace.mockClear());

describe('record a payment on the phone (S-29; AC-3.1 to 3.8)', () => {
  it('shows the dues of the flat and the primary owner before any amount is typed (AC-3.1)', async () => {
    const s = server();
    await renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await screen.findByTestId('form-dues');
    expect(screen.getByText('Dues of this flat')).toBeTruthy();
    expect(screen.getAllByText('₹2,337.50').length).toBeGreaterThan(0); // total and the open bill
    expect(screen.getByText(/^Advance/)).toBeTruthy();
    expect(screen.getByText(/2026-27\/000001/)).toBeTruthy();
    expect(screen.getByTestId('pay-amount').props.value).toBe('');
    expect(screen.getByTestId('pay-from').props.value).toBe('Asha Rao');
    expect(s.count('POST /api/v1/payments/preview')).toBe(0);
  });

  it('leaves "Received from" empty when the flat has no owner', async () => {
    const s = server({
      'GET /api/v1/flat-accounts/f1': () => json(account({ primaryOwnerName: undefined, dues: [], totalDues: '0.00' })),
    });
    await renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await screen.findByText('No dues.');
    expect(screen.getByTestId('pay-from').props.value).toBe('');
  });

  it('a late answer of the account does not overwrite what was typed in "Received from"', async () => {
    let release: () => void = () => undefined;
    const gate = new Promise<void>((resolve) => (release = resolve));
    const s = server({
      'GET /api/v1/flat-accounts/f1': (() => gate.then(() => json(account()))) as unknown as (r: Request) => Response,
    });
    await renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await fireEvent.changeText(await screen.findByTestId('pay-from'), 'Mr Shah');
    release();
    await screen.findByTestId('form-dues');
    expect(screen.getByTestId('pay-from').props.value).toBe('Mr Shah');
  });

  it('asks for the preview after the amount is typed and shows what is left', async () => {
    const s = server();
    await renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await fireEvent.changeText(await screen.findByTestId('pay-amount'), '2000');
    await waitFor(() => expect(screen.getByTestId('preview-dues-after')).toBeTruthy());
    expect(screen.getByText('Dues after this payment: ₹337.50')).toBeTruthy();
    expect(screen.getByText('Record a payment for flat BL-101')).toBeTruthy();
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
    await renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await fireEvent.changeText(await screen.findByTestId('pay-amount'), '2000');
    const left = await screen.findAllByTestId('allocation-left');
    expect(left.map((n) => n.props.children)).toEqual(['(in full)', '(₹3,337.50 left)']);
  });

  it('shows the field errors and sends nothing for an empty form', async () => {
    const s = server();
    await renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('pay-save'));
    await screen.findByText('Please correct the marked fields.');
    expect(s.count('POST /api/v1/payments')).toBe(0);
  });

  it('saves with one key, shows the receipt, and makes a new key for "Record another"', async () => {
    const s = server({ 'POST /api/v1/payments': () => json({ payment: payment() }, 201) });
    await renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await fill();
    await fireEvent.press(screen.getByTestId('pay-save'));
    await screen.findByTestId('saved-allocations');
    expect(screen.getByText(/R\/2026-27\/000001/)).toBeTruthy();
    // AC-3.3: the result offers "Download receipt"
    expect(screen.getByTestId('download-receipt')).toBeTruthy();
    const first = keys(s)[0]!;
    expect(first).toMatch(/^[0-9a-f-]{36}$/);
    await fireEvent.press(screen.getByTestId('record-another'));
    await fill('100', 'xyz987654');
    await fireEvent.press(screen.getByTestId('pay-save'));
    await screen.findByTestId('saved-allocations');
    expect(keys(s)[1]).not.toBe(first);
  });

  it('names the bill that now carries a late fee when the payment is dated before charged days (F-005 AC-12.5)', async () => {
    const hint = { billId: 'b1', billNumber: '2026-27/000001', amount: '50.00' };
    const s = server({ 'POST /api/v1/payments': () => json({ payment: payment(), lateFeeHints: [hint] }, 201) });
    await renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await fill();
    await fireEvent.press(screen.getByTestId('pay-save'));
    await screen.findByTestId('saved-allocations');
    expect(screen.getByText(/late fee of ₹50.00/)).toBeTruthy();
  });

  it('a failed save keeps the values and the same key for the next try', async () => {
    let n = 0;
    const s = server({
      'POST /api/v1/payments': () => (++n === 1 ? problem(500, 'INTERNAL_ERROR') : json({ payment: payment() }, 201)),
    });
    await renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await fill();
    await fireEvent.press(screen.getByTestId('pay-save'));
    await screen.findByText('INTERNAL_ERROR');
    expect(screen.getByTestId('pay-amount').props.value).toBe('2000');
    await fireEvent.press(screen.getByTestId('pay-save'));
    await screen.findByTestId('saved-allocations');
    const k = keys(s);
    expect(k[0]).toBe(k[1]);
  });

  it('shows the cheque fields only for a cheque', async () => {
    const s = server();
    await renderApp(<RecordPaymentScreen flatId="f1" />, { fetch: s.fetch });
    await screen.findByTestId('pay-amount');
    expect(screen.queryByTestId('pay-cheque-number')).toBeNull();
    await fireEvent.press(screen.getByTestId('pay-mode-CHEQUE'));
    expect(screen.getByTestId('pay-cheque-number')).toBeTruthy();
    expect(screen.queryByTestId('pay-reference')).toBeNull();
  });
});
