import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { PaymentsListScreen } from './PaymentsListScreen';

const viewer = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'DUES_VIEW'] };
const item = (extra: Record<string, unknown> = {}) => ({
  id: 'p1',
  receiptNumber: 'R/2026-27/000001',
  flatId: 'f1',
  flatLabel: 'BL-101',
  amount: '2500.00',
  mode: 'UPI',
  reference: 'ABC123456',
  receivedFrom: 'Asha Rao',
  receivedOn: '2026-12-20',
  status: 'RECORDED',
  ...extra,
});
const queries = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === '/api/v1/payments')
    .map((u) => Object.fromEntries(u.searchParams.entries()));

describe('payments list (S-30; AC-6.2)', () => {
  it('shows the rows, links to the receipt and a total that leaves reversed payments out', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/payments': () =>
        json({
          items: [item(), item({ id: 'p2', receiptNumber: 'R/2026-27/000002', status: 'REVERSED', amount: '100.00' })],
          page: 0,
          size: 20,
          totalItems: 2,
          liveCount: 1,
          liveTotal: '2500.00',
        }),
    });
    renderApp(<PaymentsListScreen />, { fetch: s.fetch });
    expect(await screen.findByRole('link', { name: 'Open receipt R/2026-27/000001' })).toHaveAttribute(
      'href',
      '/payments/p1',
    );
    expect(screen.getByTestId('payments-summary')).toHaveTextContent('1 payments · total ₹2,500.00');
    expect(screen.getByRole('cell', { name: 'Reversed' })).toBeInTheDocument();
  });

  it('shows every column of AC-6.1, with the reference (the cheque number for a cheque)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/payments': () =>
        json({
          items: [
            item(),
            item({
              id: 'p2',
              receiptNumber: 'R/2026-27/000002',
              mode: 'CHEQUE',
              reference: '123456',
              receivedFrom: 'Bela Joshi',
            }),
          ],
          page: 0,
          size: 20,
          totalItems: 2,
          liveCount: 2,
          liveTotal: '5000.00',
        }),
    });
    renderApp(<PaymentsListScreen />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Open receipt R/2026-27/000001' });
    const headers = screen.getAllByRole('columnheader').map((h) => h.textContent);
    for (const name of ['Receipt', 'Flat', 'Received on', 'Mode', 'Received from', 'Reference', 'Amount', 'Status']) {
      expect(headers.some((h) => h?.startsWith(name))).toBe(true);
    }
    const rows = screen.getAllByRole('row');
    expect(rows[1]).toHaveTextContent('ABC123456');
    expect(rows[2]).toHaveTextContent('123456');
    expect(rows[2]).toHaveTextContent('Cheque');
  });

  it('asks the server for a filter, and for the newest receipt first by default', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/payments': () =>
        json({ items: [item()], page: 0, size: 20, totalItems: 1, liveCount: 1, liveTotal: '2500.00' }),
    });
    renderApp(<PaymentsListScreen />, { fetch: s.fetch });
    await screen.findByTestId('payments-summary');
    expect(queries(s)[0]).toMatchObject({ sort: 'receiptNumber,desc' });
    await userEvent.selectOptions(screen.getByLabelText('Mode'), 'CHEQUE');
    await screen.findByTestId('payments-summary');
    expect(queries(s).at(-1)).toMatchObject({ mode: 'CHEQUE' });
  });
});
