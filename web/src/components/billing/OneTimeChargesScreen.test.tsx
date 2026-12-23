import { fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { CHARGE_ID, chargeItem, TITLE } from './chargeTestData';
import { OneTimeChargesScreen } from './OneTimeChargesScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLING_MANAGE', 'BILLS_VIEW'] };
const server = (items: unknown[] = [chargeItem()], me: object = admin) =>
  fakeServer({
    'GET /api/v1/me': () => json(me),
    'GET /api/v1/one-time-charges': () => json({ items, page: 0, size: 20, totalItems: items.length }),
  });
const lastQuery = (s: { fetch: unknown }) =>
  Object.fromEntries(
    (s.fetch as { mock: { calls: [Request][] } }).mock.calls
      .map(([r]) => new URL(r.url))
      .filter((u) => u.pathname === '/api/v1/one-time-charges')
      .at(-1)!
      .searchParams.entries(),
  );

describe('one-time charges (S-42; F-006 AC-4.1)', () => {
  it('shows title, category, dates, flats, total, status and who issued it, with a link to the charge', async () => {
    const others = [
      chargeItem({ id: 'c2', title: 'Ganesh festival', category: 'EVENT', status: 'PARTLY_CANCELLED' }),
      chargeItem({ id: 'c3', title: 'Fine: parking', category: 'FINE', status: 'CANCELLED' }),
    ];
    renderApp(<OneTimeChargesScreen />, { fetch: server([chargeItem(), ...others]).fetch });
    // the title is text, also when it looks like HTML
    const link = await screen.findByRole('link', { name: `Open the charge ${TITLE}` });
    expect(link).toHaveTextContent(TITLE);
    expect(link).toHaveAttribute('href', `/billing/charges/${CHARGE_ID}`);
    const [, first, second, third] = screen.getAllByRole('row');
    for (const text of [
      'Repairs and works',
      '23-Dec-2026',
      '07-Jan-2027',
      '248',
      '₹24,80,000.00',
      'Issued',
      'Meera Joshi',
    ])
      expect(first).toHaveTextContent(text);
    expect(second).toHaveTextContent('Event or festival');
    expect(second).toHaveTextContent('Partly cancelled');
    expect(third).toHaveTextContent('Fine / penalty');
    expect(third).toHaveTextContent('Cancelled');
  });

  it('asks for 20 a page in the order of the server, and filters by category, dates and title', async () => {
    const s = server();
    renderApp(<OneTimeChargesScreen />, { fetch: s.fetch });
    await screen.findByRole('table');
    expect(lastQuery(s)).toEqual({ size: '20' });
    await userEvent.selectOptions(screen.getByLabelText('Category'), 'FINE');
    fireEvent.change(screen.getByLabelText('Charge date from'), { target: { value: '2026-12-01' } });
    fireEvent.change(screen.getByLabelText('Charge date to'), { target: { value: '2026-12-31' } });
    await userEvent.type(screen.getByLabelText('Search by title'), 'lift');
    await waitFor(() =>
      expect(lastQuery(s)).toEqual({
        size: '20',
        category: 'FINE',
        chargeDateFrom: '2026-12-01',
        chargeDateTo: '2026-12-31',
        search: 'lift',
      }),
    );
    await userEvent.click(screen.getByRole('button', { name: 'Sort by Total' }));
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ sort: 'total,asc' }));
  });

  it('"New one-time charge" is there with BILLING_MANAGE only (AC-8.3)', async () => {
    const first = renderApp(<OneTimeChargesScreen />, { fetch: server([]).fetch });
    expect(await screen.findByText('No one-time charges yet.')).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: 'New one-time charge' })).toHaveAttribute(
      'href',
      '/billing/charges/new',
    );
    first.unmount();
    const viewer = { ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW'] };
    renderApp(<OneTimeChargesScreen />, { fetch: server([], viewer).fetch });
    expect(await screen.findByRole('link', { name: 'One-time charges' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'New one-time charge' })).not.toBeInTheDocument();
  });

  it('says so when the list cannot be loaded', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/one-time-charges': () => problem(400, 'VALIDATION_FAILED'),
    });
    renderApp(<OneTimeChargesScreen />, { fetch: s.fetch });
    expect(await screen.findByText('The one-time charges could not be loaded.')).toBeInTheDocument();
  });
});
