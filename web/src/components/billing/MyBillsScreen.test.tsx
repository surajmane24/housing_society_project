import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { billItem } from './billTestData';
import { oneTimeItem, TITLE } from './chargeTestData';
import { MyBillsScreen } from './MyBillsScreen';

const resident = {
  ...ME,
  roles: ['OWNER'],
  permissions: ['PROFILE_OWN', 'MY_BILLS'],
  flatLabels: ['BL-102', 'BL-103'],
};
const one = { flatId: 'f1', label: 'BL-102', relation: 'OWNER' };
const two = { flatId: 'f2', label: 'BL-103', relation: 'OWNER' };
const page = (flats: unknown[], items: unknown[]) => ({ flats, items, page: 0, size: 20, totalItems: items.length });
const queries = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === '/api/v1/my-bills')
    .map((u) => Object.fromEntries(u.searchParams.entries()));

describe('My bills (S-26; AC-13.1, 13.6)', () => {
  it('lists the bills with a link to each, cancelled ones with their status', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills': () =>
        json(
          page(
            [one],
            [
              billItem({ flatLabel: 'BL-102' }),
              billItem({ id: 'b2', billNumber: '2026-27/000002', status: 'CANCELLED' }),
            ],
          ),
        ),
    });
    renderApp(<MyBillsScreen />, { fetch: s.fetch });
    expect(await screen.findByRole('link', { name: 'Open bill 2026-27/000001' })).toHaveAttribute(
      'href',
      '/my-bills/b1',
    );
    expect(screen.getAllByText('Cancelled').length).toBeGreaterThan(0);
  });

  it('shows the payment status and the outstanding amount of each live bill, and only "Cancelled" for a cancelled one (AC-7.1)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills': () =>
        json(
          page(
            [one],
            [
              billItem({ id: 'b1', billNumber: '2026-27/000001', paymentStatus: 'UNPAID', outstanding: '3837.50' }),
              billItem({
                id: 'b2',
                billNumber: '2026-27/000002',
                paymentStatus: 'PARTLY_PAID',
                outstanding: '1000.00',
              }),
              billItem({ id: 'b3', billNumber: '2026-27/000003', paymentStatus: 'PAID', outstanding: '0.00' }),
              billItem({
                id: 'b4',
                billNumber: '2026-27/000004',
                paymentStatus: 'UNPAID',
                overdue: true,
                outstanding: '500.00',
              }),
              billItem({ id: 'b5', billNumber: '2026-27/000005', status: 'CANCELLED' }),
            ],
          ),
        ),
    });
    renderApp(<MyBillsScreen />, { fetch: s.fetch });
    expect(await screen.findByTestId('payment-status-2026-27/000001')).toHaveTextContent('Unpaid');
    expect(screen.getByTestId('payment-status-2026-27/000002')).toHaveTextContent('Partly paid');
    expect(screen.getByTestId('payment-status-2026-27/000003')).toHaveTextContent('Paid');
    expect(screen.getByTestId('payment-status-2026-27/000004')).toHaveTextContent('Unpaid · Overdue'); // both words (AC-7.1)
    expect(screen.queryByTestId('payment-status-2026-27/000005')).not.toBeInTheDocument();
    expect(screen.getByRole('columnheader', { name: 'Unpaid' })).toBeInTheDocument();
    const rows = screen.getAllByRole('row');
    expect(rows[1]).toHaveTextContent('₹3,837.50');
    expect(rows[2]).toHaveTextContent('₹1,000.00');
    expect(rows[5]).toHaveTextContent('Cancelled');
    expect(rows[5]).not.toHaveTextContent(/Unpaid|Partly paid|Paid|Overdue/);
  });

  it('shows the flat filter only with two or more flats, and asks for that flat', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills': () => json(page([one, two], [billItem()])),
    });
    renderApp(<MyBillsScreen />, { fetch: s.fetch });
    await userEvent.selectOptions(await screen.findByLabelText('Flat'), 'f2');
    await screen.findByRole('link', { name: 'Open bill 2026-27/000001' });
    expect(queries(s).at(-1)).toMatchObject({ flatId: 'f2' });
  });

  it('has no flat filter with one flat', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills': () => json(page([one], [billItem()])),
    });
    renderApp(<MyBillsScreen />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Open bill 2026-27/000001' });
    expect(screen.queryByLabelText('Flat')).not.toBeInTheDocument();
  });

  it('says there are no bills yet', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills': () => json(page([one], [])),
    });
    renderApp(<MyBillsScreen />, { fetch: s.fetch });
    expect(await screen.findByText('You have no bills yet.')).toBeInTheDocument();
  });
});

describe('one-time bills in My bills (F-006 AC-6.1)', () => {
  it('shows the title of the charge, total, due date, payment status and what is unpaid', async () => {
    const item = oneTimeItem({ paymentStatus: 'PARTLY_PAID', overdue: true, outstanding: '837.50' });
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/my-bills': () => json(page([one], [item, billItem({ kind: 'MONTHLY' })])),
    });
    renderApp(<MyBillsScreen />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Open bill 2026-27/000512' });
    const [, first, second] = screen.getAllByRole('row');
    for (const text of [TITLE, '₹10,000.00', '07-Jan-2027', 'Partly paid · Overdue', '₹837.50'])
      expect(first).toHaveTextContent(text);
    expect(second).toHaveTextContent('December 2026');
  });
});
