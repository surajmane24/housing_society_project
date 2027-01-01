import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { account } from './paymentTestData';
import { FlatAccountScreen } from './FlatAccountScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'PAYMENTS_MANAGE', 'DUES_VIEW'] };
const viewer = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'DUES_VIEW'] };

describe('flat account (S-28; AC-6.1, 6.4)', () => {
  it('shows the totals, the oldest due and the open dues with the overdue ones marked', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
    });
    renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    expect(await screen.findByTestId('total-dues')).toHaveTextContent('₹2,337.50');
    expect(screen.getByTestId('advance')).toHaveTextContent('₹0.00');
    expect(screen.getByText(/01-Dec-2026 \(19 days overdue\)/)).toBeInTheDocument();
    expect(screen.getByTestId('open-dues')).toHaveTextContent('2026-27/000001');
    // the column, and for a phone the line under the due with what is still to pay and the day (B-129)
    expect(screen.getAllByText('Overdue', { selector: 'span' })).toHaveLength(2);
    const stacked = ['dueDate', 'outstanding', 'status'].map(
      (key) => document.querySelector(`[data-stacked="${key}"]`)?.textContent,
    );
    expect(stacked).toEqual(['Due date: 01-Dec-2026', 'Still to pay: ₹2,337.50', 'Overdue']);
    expect(screen.getByRole('link', { name: 'Record payment' })).toHaveAttribute('href', '/dues/f1/pay');
  });

  /** B-043 (AC-B043.3) */
  it('has a status in every row: Overdue, or what is paid of a due that is not overdue, or "-"', async () => {
    const due = (n: number, extra: Record<string, unknown>) => ({
      kind: 'BILL',
      billId: `b${n}`,
      billNumber: `2026-27/00000${n}`,
      billingMonth: '2026-12',
      dueDate: '2026-12-31',
      outstanding: '100.00',
      overdue: false,
      ...extra,
    });
    const dues = [
      due(1, { overdue: true, paymentStatus: 'PARTLY_PAID' }),
      due(2, { paymentStatus: 'UNPAID' }),
      due(3, { paymentStatus: 'PARTLY_PAID' }),
      due(4, {}),
    ];
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flat-accounts/f1': () => json(account({ dues })),
    });
    renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    const rows = within(await screen.findByTestId('open-dues')).getAllByRole('row');
    expect(rows.slice(1).map((r) => within(r).getAllByRole('cell').at(-1)!.textContent)).toEqual([
      'Overdue',
      'Unpaid',
      'Partly paid',
      '-',
    ]);
  });

  it('names the opening dues by their date and shows "No dues" for a clear flat; a viewer cannot record', async () => {
    const opening = account({
      dues: [
        { kind: 'OPENING', duesBefore: '2026-12-01', dueDate: '2026-11-30', outstanding: '800.00', overdue: true },
      ],
    });
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/flat-accounts/f1': () => json(opening),
      'GET /api/v1/flat-accounts/f2': () => json(account({ dues: [], totalDues: '0.00', daysOverdue: 0 })),
    });
    const first = renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    expect(await screen.findByText('Dues before 01-Dec-2026')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Record payment' })).not.toBeInTheDocument();
    first.unmount();
    renderApp(<FlatAccountScreen flatId="f2" />, { fetch: s.fetch });
    expect(await screen.findByText('No dues.')).toBeInTheDocument();
  });
});

describe('the payments of the flat on its account (AC-9.4)', () => {
  const pay = (n: number, extra: Record<string, unknown> = {}) => ({
    id: 'p' + n,
    receiptNumber: 'R/2026-27/' + String(n).padStart(6, '0'),
    flatId: 'f1',
    flatLabel: 'BL-101',
    amount: '1000.00',
    mode: 'UPI',
    reference: 'REF' + n,
    receivedFrom: 'Asha Rao',
    receivedOn: '2026-12-10',
    status: 'RECORDED',
    ...extra,
  });

  it('lists them newest first with the reversed ones and their status, each opening its receipt', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
      'GET /api/v1/payments': () =>
        json({
          items: [pay(2, { status: 'REVERSED' }), pay(1)],
          page: 0,
          size: 10,
          totalItems: 2,
          liveCount: 1,
          liveTotal: '1000.00',
        }),
    });
    renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    const box = await screen.findByTestId('flat-payments');
    expect(await screen.findByRole('link', { name: 'Open receipt R/2026-27/000002' })).toHaveAttribute(
      'href',
      '/payments/p2',
    );
    expect(screen.getByRole('link', { name: 'Open receipt R/2026-27/000001' })).toHaveAttribute('href', '/payments/p1');
    expect(box).toHaveTextContent('Payments of this flat');
    expect(box).toHaveTextContent('Reversed');
    expect(box).toHaveTextContent('Recorded');
    const call = s.calls.find((c) => c.key === 'GET /api/v1/payments');
    expect(call).toBeDefined();
    const url = (s.fetch as unknown as { mock: { calls: [Request][] } }).mock.calls
      .map(([r]) => new URL(r.url))
      .find((u) => u.pathname === '/api/v1/payments')!;
    expect(Object.fromEntries(url.searchParams)).toMatchObject({
      flatId: 'f1',
      sort: 'receiptNumber,desc',
      page: '0',
      size: '10',
    });
  });

  it('never says "no payment" when they could not be loaded, and names the time to wait (B-131)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
      'GET /api/v1/payments': () => problem(429, 'RATE_LIMITED', { limit: 'reads', retryAfterSeconds: 120 }),
    });
    renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    const box = await screen.findByTestId('flat-payments');
    expect(await within(box).findByText('Too many requests. Please try again in 2 minutes.')).toBeInTheDocument();
    expect(within(box).getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });

  it('says so when the flat has no payment, and shows more than ten payments on pages', async () => {
    const many = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
      'GET /api/v1/payments': (r: Request) => {
        const page = Number(new URL(r.url).searchParams.get('page'));
        const items = Array.from({ length: page === 2 ? 5 : 10 }, (_, i) => pay(25 - page * 10 - i));
        return json({ items, page, size: 10, totalItems: 25, liveCount: 25, liveTotal: '25000.00' });
      },
    });
    const first = renderApp(<FlatAccountScreen flatId="f1" />, { fetch: many.fetch });
    expect(await screen.findByRole('link', { name: 'Open receipt R/2026-27/000025' })).toBeInTheDocument();
    expect(screen.getByText('Page 1 of 3')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(await screen.findByRole('link', { name: 'Open receipt R/2026-27/000015' })).toBeInTheDocument();
    expect(screen.getByText('Page 2 of 3')).toBeInTheDocument();
    first.unmount();
    const none = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flat-accounts/f1': () => json(account()),
      'GET /api/v1/payments': () =>
        json({ items: [], page: 0, size: 10, totalItems: 0, liveCount: 0, liveTotal: '0.00' }),
    });
    renderApp(<FlatAccountScreen flatId="f1" />, { fetch: none.fetch });
    expect(await screen.findByText('No payments yet.')).toBeInTheDocument();
  });
});

describe('reminder text (S-28; F-005 US-17)', () => {
  const serve = (a = account()) =>
    fakeServer({ 'GET /api/v1/me': () => json(viewer), 'GET /api/v1/flat-accounts/f1': () => json(a) });

  it('shows a text with society, flat, total, overdue and oldest date, in the language chosen, and says HSP sends nothing', async () => {
    const s = serve();
    renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Reminder text' }));
    const text = await screen.findByTestId('reminder-text');
    expect(text).toHaveTextContent('Green Meadows Society');
    expect(text).toHaveTextContent('BL-101');
    expect(text).toHaveTextContent('₹2,337.50');
    expect(text).toHaveTextContent('01-Dec-2026');
    expect(screen.getByText('HSP does not send this message. Copy it and send it yourself.')).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Language'), 'hi');
    expect(screen.getByTestId('reminder-text')).toHaveTextContent('मेंटेनेंस बकाया');
    expect(screen.getByTestId('reminder-text')).not.toHaveTextContent('Asha');
  });

  it('copies the text', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    const s = serve();
    renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Reminder text' }));
    await userEvent.click(await screen.findByRole('button', { name: 'Copy the text' }));
    expect(writeText).toHaveBeenCalledWith(expect.stringContaining('BL-101'));
    expect(await screen.findByText('Copied.')).toBeInTheDocument();
  });

  it('is not offered for a flat without dues', async () => {
    const s = serve(account({ dues: [], totalDues: '0.00', daysOverdue: 0 }));
    renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    await screen.findByTestId('total-dues');
    expect(screen.queryByRole('button', { name: 'Reminder text' })).not.toBeInTheDocument();
  });
});

describe('last reminder on the flat account (F-010 AC-9.6)', () => {
  it('shows when the last reminder went and to how many people, and nothing when none went', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flat-accounts/f1': () =>
        json(account({ lastReminder: { at: '2026-12-10T07:00:00Z', recipients: 2 } })),
      'GET /api/v1/flat-accounts/f2': () => json(account()),
    });
    const first = renderApp(<FlatAccountScreen flatId="f1" />, { fetch: s.fetch });
    expect(await screen.findByTestId('last-reminder')).toHaveTextContent('10-Dec-2026, 12:30 PM, 2 people');
    first.unmount();
    renderApp(<FlatAccountScreen flatId="f2" />, { fetch: s.fetch });
    await screen.findByTestId('total-dues');
    expect(screen.queryByTestId('last-reminder')).not.toBeInTheDocument();
  });
});
