import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { billItem } from './billTestData';
import { BillsListScreen } from './BillsListScreen';
import { CHARGE_ID, chargeDetails, oneTimeItem, TITLE } from './chargeTestData';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLING_MANAGE', 'BILLS_VIEW', 'FLATS_VIEW'] };
const committee = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'FLATS_VIEW'] };
const page = (items: unknown[], liveTotal = '3837.50') => ({
  items,
  page: 0,
  size: 20,
  totalItems: items.length,
  liveTotal,
});
const queries = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === '/api/v1/bills')
    .map((u) => Object.fromEntries(u.searchParams.entries()));
const base = (extra: Record<string, (r: Request) => Response> = {}, me: object = admin) =>
  fakeServer({
    'GET /api/v1/me': () => json(me),
    'GET /api/v1/wings': () =>
      json({ items: [{ id: 'w1', code: 'BL', version: 1 }], page: 0, size: 100, totalItems: 1 }),
    'GET /api/v1/bills': () =>
      json(
        page(
          [
            billItem(),
            billItem({
              id: 'b2',
              billNumber: '2026-27/000002',
              flatLabel: 'BL-G01',
              billedTo: [],
              status: 'CANCELLED',
              total: '1500.00',
            }),
          ],
          '3837.50',
        ),
      ),
    ...extra,
  });

describe('bills list (S-24; AC-11.3, 12.1, 12.5)', () => {
  it('shows number, flat, billed to, month, total, due date and status, and the live total in the summary', async () => {
    renderApp(<BillsListScreen />, { fetch: base().fetch });
    expect(await screen.findByRole('link', { name: 'Open bill 2026-27/000001' })).toHaveAttribute('href', '/bills/b1');
    expect(screen.getAllByText('₹3,837.50').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Owner not recorded').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Cancelled').length).toBeGreaterThan(0);
    expect(screen.getByTestId('bills-summary')).toHaveTextContent('2 bills · live total ₹3,837.50');
  });

  it('sends the filters it was given and the status the person picks', async () => {
    const s = base();
    renderApp(<BillsListScreen initialMonth="2026-12" />, { fetch: s.fetch });
    await screen.findByTestId('bills-summary');
    expect(queries(s)[0]).toMatchObject({ month: '2026-12' });
    await userEvent.selectOptions(screen.getByLabelText('Status'), 'CANCELLED');
    await screen.findByTestId('bills-summary');
    expect(queries(s).at(-1)).toMatchObject({ month: '2026-12', status: 'CANCELLED' });
  });

  it('a flat from the address shows as a removable chip', async () => {
    const s = base({
      'GET /api/v1/flats/00000000-0000-4000-8000-000000000201': () => json({ id: 'f1', label: 'BL-101', version: 1 }),
    });
    renderApp(<BillsListScreen initialFlatId="00000000-0000-4000-8000-000000000201" />, { fetch: s.fetch });
    expect(await screen.findByText('Flat BL-101')).toBeInTheDocument();
    expect(queries(s)[0]).toMatchObject({ flatId: '00000000-0000-4000-8000-000000000201' });
    await userEvent.click(screen.getByRole('button', { name: 'Show bills of all flats' }));
    await screen.findByTestId('bills-summary');
    expect(screen.queryByTestId('flat-chip')).not.toBeInTheDocument();
    expect(queries(s).at(-1)).not.toHaveProperty('flatId');
  });

  it('offers "Cancel all bills of the month" only with a month and BILLING_MANAGE', async () => {
    renderApp(<BillsListScreen />, { fetch: base().fetch });
    await screen.findByTestId('bills-summary');
    expect(screen.queryByRole('button', { name: /Cancel all bills of/ })).not.toBeInTheDocument();
  });

  it('a committee member sees no cancel button even with a month', async () => {
    renderApp(<BillsListScreen initialMonth="2026-12" />, { fetch: base({}, committee).fetch });
    await screen.findByTestId('bills-summary');
    expect(screen.queryByRole('button', { name: /Cancel all bills of/ })).not.toBeInTheDocument();
  });

  it('cancelling the month needs a reason and the month typed as shown, then sends the month twice', async () => {
    const s = base({ 'POST /api/v1/bills/cancel-month': () => json({ month: '2026-12', cancelled: 4 }) });
    renderApp(<BillsListScreen initialMonth="2026-12" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Cancel all bills of December 2026' }));
    const dialog = await screen.findByRole('alertdialog');
    await userEvent.type(within(dialog).getByLabelText(/Reason/), 'Wrong rates');
    await userEvent.type(within(dialog).getByLabelText('Type the month'), 'November 2026');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Cancel all bills' }));
    expect(await within(dialog).findByText('Type the month exactly as shown')).toBeInTheDocument();
    expect(s.count('POST /api/v1/bills/cancel-month')).toBe(0);
    const typed = within(dialog).getByLabelText('Type the month');
    await userEvent.clear(typed);
    await userEvent.type(typed, 'december 2026');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Cancel all bills' }));
    expect(await screen.findByText('4 bills of December 2026 were cancelled.')).toBeInTheDocument();
    expect(s.calls.find((c) => c.key === 'POST /api/v1/bills/cancel-month')!.body).toEqual({
      month: '2026-12',
      confirmMonth: '2026-12',
      reason: 'Wrong rates',
    });
  });

  it('a refusal stays inside the dialog', async () => {
    const s = base({ 'POST /api/v1/bills/cancel-month': () => problem(409, 'BILL_HAS_PAYMENT') });
    renderApp(<BillsListScreen initialMonth="2026-12" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Cancel all bills of December 2026' }));
    const dialog = await screen.findByRole('alertdialog');
    await userEvent.type(within(dialog).getByLabelText(/Reason/), 'Wrong rates');
    await userEvent.type(within(dialog).getByLabelText('Type the month'), 'December 2026');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Cancel all bills' }));
    expect(await within(dialog).findByRole('alert')).toBeInTheDocument();
    expect(screen.getByRole('alertdialog')).toBeInTheDocument();
  });

  it('says there are no bills yet', async () => {
    renderApp(<BillsListScreen />, { fetch: base({ 'GET /api/v1/bills': () => json(page([], '0.00')) }).fetch });
    expect(await screen.findByText('No bills yet.')).toBeInTheDocument();
  });

  it('shows payment status and what is unpaid, filters by payment status, and the unpaid total (F-005 AC-7.1, 7.2)', async () => {
    const s = base({
      'GET /api/v1/bills': () =>
        json({
          ...page([
            billItem({ paymentStatus: 'PARTLY_PAID', overdue: false, outstanding: '337.50' }),
            billItem({
              id: 'b3',
              billNumber: '2026-27/000003',
              paymentStatus: 'UNPAID',
              overdue: true,
              outstanding: '2337.50',
            }),
          ]),
          outstandingTotal: '2675.00',
        }),
    });
    renderApp(<BillsListScreen />, { fetch: s.fetch });
    // each twice: the column, and for a phone the line under the number (B-129)
    const inBoth = (number: string) =>
      screen.getAllByTestId(`payment-status-2026-27/${number}`).map((e) => e.textContent);
    await screen.findByTestId('bills-summary');
    expect(inBoth('000001')).toEqual(['Partly paid', 'Partly paid']);
    expect(inBoth('000003')).toEqual(['Unpaid · Overdue', 'Unpaid · Overdue']); // both words (AC-7.1)
    expect([...document.querySelectorAll('[data-stacked="outstanding"]')].at(-1)).toHaveTextContent(
      'Unpaid: ₹2,337.50',
    );
    expect(screen.getByTestId('bills-summary')).toHaveTextContent('unpaid ₹2,675.00');
    await userEvent.selectOptions(screen.getByLabelText('Payment'), 'UNPAID');
    await screen.findByTestId('bills-summary');
    expect(queries(s).at(-1)).toMatchObject({ paymentStatus: 'UNPAID' });
    // the Overdue filter of AC-7.2
    await userEvent.selectOptions(screen.getByLabelText('Payment'), '');
    await userEvent.selectOptions(screen.getByLabelText('Overdue only'), 'true');
    await screen.findByTestId('bills-summary');
    await waitFor(() => expect(queries(s).at(-1)).toMatchObject({ overdue: 'true' }));
    expect(queries(s).at(-1)).not.toHaveProperty('paymentStatus');
  });
});

describe('one-time bills in the bills list (F-006 AC-4.2, 4.3)', () => {
  it('shows the title of the charge where a monthly bill shows its month, and filters by kind', async () => {
    const s = base({ 'GET /api/v1/bills': () => json(page([billItem({ kind: 'MONTHLY' }), oneTimeItem()])) });
    renderApp(<BillsListScreen />, { fetch: s.fetch });
    expect(await screen.findByRole('columnheader', { name: 'Month / charge' })).toBeInTheDocument();
    const rows = screen.getAllByRole('row');
    expect(rows[1]).toHaveTextContent('December 2026');
    expect(rows[2]).toHaveTextContent(TITLE);
    expect(rows[2]).not.toHaveTextContent('December 2026');
    await userEvent.selectOptions(screen.getByLabelText('Kind'), 'One-time');
    await waitFor(() => expect(queries(s).at(-1)).toMatchObject({ kind: 'ONE_TIME' }));
  });

  it('a charge from the address shows as a removable chip with its title', async () => {
    const s = base({ [`GET /api/v1/one-time-charges/${CHARGE_ID}`]: () => json(chargeDetails()) });
    renderApp(<BillsListScreen initialChargeId={CHARGE_ID} />, { fetch: s.fetch });
    await waitFor(() => expect(screen.getByTestId('charge-chip')).toHaveTextContent(`Charge: ${TITLE}`));
    expect(queries(s)[0]).toMatchObject({ chargeId: CHARGE_ID });
    await userEvent.click(screen.getByRole('button', { name: 'Show bills of all charges' }));
    await waitFor(() => expect(queries(s).at(-1)).not.toHaveProperty('chargeId'));
    expect(screen.queryByTestId('charge-chip')).not.toBeInTheDocument();
  });
});

describe('filter by bill date (F-012 AC-4.3)', () => {
  it('sends the first and the last bill date and shows the sums of the bills between them', async () => {
    const s = base({ 'GET /api/v1/bills': () => json({ ...page([billItem()]), outstandingTotal: '10.00' }) });
    renderApp(<BillsListScreen />, { fetch: s.fetch });
    await screen.findByTestId('bills-summary');
    expect(queries(s)[0]).not.toHaveProperty('billDateFrom');
    fireEvent.change(screen.getByLabelText('Bill date from'), { target: { value: '2026-12-01' } });
    fireEvent.change(screen.getByLabelText('Bill date to'), { target: { value: '2026-12-31' } });
    await waitFor(() =>
      expect(queries(s).at(-1)).toMatchObject({ billDateFrom: '2026-12-01', billDateTo: '2026-12-31' }),
    );
    expect(queries(s).at(-1)).not.toHaveProperty('month');
    expect(await screen.findByTestId('bills-summary')).toHaveTextContent('live total ₹3,837.50 · unpaid ₹10.00');
  });
});
