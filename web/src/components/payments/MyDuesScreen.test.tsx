import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { fakeServer, json, problem, ME, renderApp } from '@/test/renderApp';
import { MyDuesScreen } from './MyDuesScreen';
import { PaymentScreen } from './PaymentScreen';
import { payment } from './paymentTestData';

const viewer = { ...ME, permissions: ['PROFILE_OWN', 'MY_DUES', 'MY_BILLS'], flatLabels: ['BL-101'] };
const due = (extra: Record<string, unknown> = {}) => ({
  kind: 'BILL',
  billId: 'b1',
  billNumber: '2026-27/000002',
  billingMonth: '2027-02',
  dueDate: '2027-02-16',
  outstanding: '3849.52',
  overdue: true,
  ...extra,
});
const flatDues = (extra: Record<string, unknown> = {}) => ({
  flatId: 'f1',
  flatLabel: 'BL-101',
  relation: 'OWNER',
  totalDues: '3849.52',
  overdueAmount: '3849.52',
  advance: '0.00',
  dues: [due()],
  ...extra,
});
const payments = (items: unknown[] = [payment()], flats = [{ flatId: 'f1', label: 'BL-101', relation: 'OWNER' }]) =>
  json({ items, page: 0, size: 20, totalItems: items.length, flats });

describe('My dues and payments (S-33; F-005 US-15)', () => {
  it('an owner sees total, overdue, advance, the open dues with a link to the bill, and the payments', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-dues': () => json({ flats: [flatDues({ openingDues: '800.00' })] }),
      'GET /api/v1/my-payments': () => payments(),
    });
    renderApp(<MyDuesScreen />, { fetch: s.fetch });
    expect(await screen.findByTestId('my-total')).toHaveTextContent('₹3,849.52');
    expect(screen.getByTestId('my-overdue')).toHaveTextContent('₹3,849.52');
    expect(screen.getByTestId('my-advance')).toBeInTheDocument();
    expect(screen.getByTestId('my-opening')).toHaveTextContent('₹800.00');
    expect(screen.getByRole('link', { name: /2027/ })).toHaveAttribute('href', '/my-bills/b1');
    expect(await screen.findByRole('link', { name: 'Open receipt R/2026-27/000001' })).toHaveAttribute(
      'href',
      '/my-payments/p1',
    );
  });

  it('a one-time bill is among the open dues with its title and due date, never with an empty month (F-006 AC-6.3)', async () => {
    const title = '<b>Lift</b> & pump';
    const oneTime = due({
      billId: 'b9',
      billNumber: '2026-27/000512',
      billKind: 'ONE_TIME',
      billingMonth: undefined,
      title,
      dueDate: '2027-01-07',
      outstanding: '837.50',
    });
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-dues': () => json({ flats: [flatDues({ totalDues: '4687.02', dues: [oneTime, due()] })] }),
      'GET /api/v1/my-payments': () => payments([]),
    });
    renderApp(<MyDuesScreen />, { fetch: s.fetch });
    const link = await screen.findByRole('link', { name: `2026-27/000512 · ${title}` });
    expect(link).toHaveAttribute('href', '/my-bills/b9');
    expect(link.closest('tr')).toHaveTextContent('07-Jan-2027');
    expect(link.closest('tr')).toHaveTextContent('₹837.50');
    expect(screen.getByRole('link', { name: '2026-27/000002 · February 2027' })).toBeInTheDocument();
    expect(screen.getByTestId('my-total')).toHaveTextContent('₹4,687.02');
  });

  it('a tenant gets no advance and no opening figure, only what the server sent', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-dues': () =>
        json({ flats: [flatDues({ relation: 'TENANT', advance: null, openingDues: null })] }),
      'GET /api/v1/my-payments': () => payments([], []),
    });
    renderApp(<MyDuesScreen />, { fetch: s.fetch });
    await screen.findByTestId('my-total');
    expect(screen.queryByTestId('my-advance')).not.toBeInTheDocument();
    expect(screen.queryByTestId('my-opening')).not.toBeInTheDocument();
    expect(screen.getByText(/from the day you moved in/)).toBeInTheDocument();
  });

  it('says "No dues" and "No payment" when there are none', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-dues': () => json({ flats: [flatDues({ totalDues: '0.00', overdueAmount: '0.00', dues: [] })] }),
      'GET /api/v1/my-payments': () => payments([]),
    });
    renderApp(<MyDuesScreen />, { fetch: s.fetch });
    expect(await screen.findByTestId('my-no-dues')).toHaveTextContent('No dues');
    expect(await screen.findByText('No payment is shown yet.')).toBeInTheDocument();
  });

  it('the flat filter shows only with two flats and asks the server', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-dues': () => json({ flats: [flatDues(), flatDues({ flatId: 'f2', flatLabel: 'BL-102' })] }),
      'GET /api/v1/my-payments': () =>
        payments(
          [payment()],
          [
            { flatId: 'f1', label: 'BL-101', relation: 'OWNER' },
            { flatId: 'f2', label: 'BL-102', relation: 'OWNER' },
          ],
        ),
    });
    renderApp(<MyDuesScreen />, { fetch: s.fetch });
    await userEvent.selectOptions(await screen.findByLabelText('Flat'), 'f2');
    await waitFor(() => {
      const urls = (s.fetch as unknown as { mock: { calls: [Request][] } }).mock.calls.map(([r]) => r.url);
      expect(urls.some((u) => u.includes('/api/v1/my-payments') && u.includes('flatId=f2'))).toBe(true);
    });
  });

  it('shows a load error in words', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-dues': () => problem(500, 'INTERNAL_ERROR'),
      'GET /api/v1/my-payments': () => payments([]),
    });
    renderApp(<MyDuesScreen />, { fetch: s.fetch });
    expect(await screen.findByRole('alert')).toBeInTheDocument();
  });
});

describe('one of my payments (S-31 own; F-005 AC-15.4)', () => {
  it('reads from the resident address, has no reverse button and no "where the money is now", and downloads the receipt', async () => {
    const own = payment({ currentUse: undefined, version: undefined });
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-payments/p1': () => json(own),
      'GET /api/v1/my-payments/p1/receipt': () =>
        new Response(new Blob(['%PDF-1.7']), {
          headers: {
            'content-type': 'application/pdf',
            'content-disposition': 'attachment; filename="Receipt-R-2026-27-000001.pdf"',
          },
        }),
    });
    const create = vi.fn(() => 'blob:x');
    Object.assign(URL, { createObjectURL: create, revokeObjectURL: vi.fn() });
    renderApp(<PaymentScreen id="p1" scope="own" />, { fetch: s.fetch });
    expect(await screen.findByTestId('receipt-title')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Reverse/ })).not.toBeInTheDocument();
    expect(screen.queryByTestId('current-use')).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Download receipt' }));
    await waitFor(() => expect(create).toHaveBeenCalled());
  });

  it('says in words when the PDF cannot be made', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/my-payments/p1': () => json(payment()),
      'GET /api/v1/my-payments/p1/receipt': () => problem(500, 'DOCUMENT_FAILED'),
    });
    renderApp(<PaymentScreen id="p1" scope="own" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Download receipt' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/PDF/);
  });
});
