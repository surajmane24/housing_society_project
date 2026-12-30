import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { DuesListScreen } from './DuesListScreen';

const viewer = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW', 'DUES_VIEW'] };
const row = (extra: Record<string, unknown> = {}) => ({
  flatId: 'f1',
  flatLabel: 'BL-101',
  primaryOwnerName: 'Asha Rao',
  totalDues: '7066.12',
  overdueAmount: '3175.00',
  daysOverdue: 19,
  oldestDueDate: '2027-01-16',
  advance: '0.00',
  ...extra,
});
const queries = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === '/api/v1/dues')
    .map((u) => Object.fromEntries(u.searchParams.entries()));

describe('dues list (S-27; F-005 US-6)', () => {
  const server = () =>
    fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/dues': () =>
        json({
          items: [row()],
          page: 0,
          size: 20,
          totalItems: 1,
          totalDues: '7066.12',
          totalOverdue: '3175.00',
          totalAdvance: '10.00',
        }),
    });

  it('shows every flat with what it owes, links to its account and the totals', async () => {
    const s = server();
    renderApp(<DuesListScreen />, { fetch: s.fetch });
    expect(await screen.findByRole('link', { name: 'Open the account of BL-101' })).toHaveAttribute('href', '/dues/f1');
    expect(screen.getByText('₹7,066.12')).toBeInTheDocument();
    expect(screen.getByTestId('dues-summary')).toHaveTextContent('Dues ₹7,066.12, overdue ₹3,175.00, advance ₹10.00');
    expect(queries(s)[0]).toMatchObject({ sort: 'totalDues,desc' });
  });

  it('names each amount that stands under the flat on a small screen (F-012 AC-13.8)', async () => {
    const s = server();
    const { container } = renderApp(<DuesListScreen />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Open the account of BL-101' });
    const stacked = [...container.querySelectorAll('[data-stacked]')].map((line) => line.textContent);
    expect(stacked).toEqual(['Asha Rao', 'Opening dues: ₹0.00', 'Bills outstanding: ₹0.00', 'Overdue: ₹3,175.00']);
  });

  it('has every column of AC-9.1 in its order, with opening dues and bills outstanding', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
      'GET /api/v1/dues': () =>
        json({
          items: [row({ openingDues: '1000.00', billsOutstanding: '6066.12' })],
          page: 0,
          size: 20,
          totalItems: 1,
          totalDues: '7066.12',
          totalOverdue: '3175.00',
          totalAdvance: '0.00',
        }),
    });
    renderApp(<DuesListScreen />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Open the account of BL-101' });
    const names = screen.getAllByRole('columnheader').map((h) => h.textContent?.replace(/[↑↓▲▼]/g, '').trim());
    expect(names).toEqual([
      'Flat',
      'Owner',
      'Opening dues',
      'Bills outstanding',
      'Total dues',
      'Overdue',
      'Oldest due',
      'Days overdue',
    ]);
    const cells = screen.getAllByRole('row')[1]!;
    // AC-9.3: the summary has the number of flats, total dues and total overdue
    expect(screen.getByTestId('dues-summary')).toHaveTextContent('Flats 1 · Dues ₹7,066.12, overdue ₹3,175.00');
    expect(cells).toHaveTextContent('₹1,000.00');
    expect(cells).toHaveTextContent('₹6,066.12');
  });

  it('asks the server for the band and the overdue filter', async () => {
    const s = server();
    renderApp(<DuesListScreen />, { fetch: s.fetch });
    await screen.findByTestId('dues-summary');
    await userEvent.selectOptions(screen.getByLabelText('Overdue by'), 'OVER_90');
    await screen.findByTestId('dues-summary');
    expect(queries(s).at(-1)).toMatchObject({ band: 'OVER_90' });
  });

  it('shows the advance column in the advance view', async () => {
    const s = server();
    renderApp(<DuesListScreen />, { fetch: s.fetch });
    await screen.findByTestId('dues-summary');
    await userEvent.selectOptions(screen.getByLabelText('Show'), 'ADVANCE');
    await screen.findByRole('columnheader', { name: /Advance/ });
    expect(queries(s).at(-1)).toMatchObject({ view: 'ADVANCE' });
  });

  it('with "Overdue only" or a band it is the defaulters list and says who decides (F-012 AC-6.4)', async () => {
    renderApp(<DuesListScreen initial={{ overdueOnly: 'true', band: 'D31_60' }} />, { fetch: server().fetch });
    await screen.findByTestId('dues-summary');
    const heading = 'Overdue dues (defaulters list)';
    const line =
      'HSP lists flats with dues past the due date. Whether a member is a defaulter under your bye-laws is for the committee to decide.';
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(heading);
    expect(screen.getByText(line)).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Overdue only'), '');
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(heading); // the band alone is enough
    await userEvent.selectOptions(screen.getByLabelText('Overdue by'), '');
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Pending dues');
    expect(screen.queryByText(line)).not.toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Overdue only'), 'true');
    await userEvent.selectOptions(screen.getByLabelText('Show'), 'ADVANCE'); // flats with an advance owe nothing
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Pending dues');
  });
});
