import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp, router } from '@/test/renderApp';
import { FlatScreen } from './FlatScreen';

const ID = '00000000-0000-4000-8000-000000000201';
const admin = { ...ME, permissions: ['PROFILE_OWN', 'FLATS_VIEW', 'FLATS_EDIT'] };
const viewer = { ...ME, permissions: ['PROFILE_OWN', 'FLATS_VIEW'] };
const flat = {
  id: ID,
  label: 'A-302',
  wing: { id: 'w', code: 'A', name: 'North' },
  number: '302',
  floor: 3,
  type: 'TWO_BHK',
  use: 'RESIDENTIAL',
  area: '850.50',
  areaBasis: 'SUPER_BUILT_UP',
  ownerLivesHere: true,
  occupancy: 'VACANT',
  ownerHousehold: { members: [] },
  hasHistory: false,
  version: 4,
};

describe('flat (S-13, flat data)', () => {
  it('shows the data with the unit and how the area is measured', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), [`GET /api/v1/flats/${ID}`]: () => json(flat) });
    renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    expect(await screen.findByTestId('flat-label')).toHaveTextContent('Flat A-302');
    expect(screen.getByTestId('flat-area')).toHaveTextContent('850.50 sq.ft');
    expect(screen.getByText('Super built-up area')).toBeInTheDocument();
    expect(screen.getByText('A – North')).toBeInTheDocument();
  });

  it('shows no change buttons to somebody who may only look', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(viewer), [`GET /api/v1/flats/${ID}`]: () => json(flat) });
    renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    await screen.findByTestId('flat-label');
    expect(screen.queryByRole('link', { name: 'Edit flat' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Delete flat' })).not.toBeInTheDocument();
  });

  it('links to the bills of this flat for somebody who may see bills, and only then (AC-12.5)', async () => {
    const withBills = { ...viewer, permissions: [...viewer.permissions, 'BILLS_VIEW'] };
    const s = fakeServer({ 'GET /api/v1/me': () => json(withBills), [`GET /api/v1/flats/${ID}`]: () => json(flat) });
    renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    expect(await screen.findByRole('link', { name: 'Bills' })).toHaveAttribute('href', `/bills?flatId=${ID}`);
  });

  it('links to the dues account of this flat only with DUES_VIEW (F-005 AC-6.4)', async () => {
    const withDues = { ...viewer, permissions: [...viewer.permissions, 'DUES_VIEW'] };
    const s = fakeServer({ 'GET /api/v1/me': () => json(withDues), [`GET /api/v1/flats/${ID}`]: () => json(flat) });
    const first = renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    expect(await screen.findByRole('link', { name: 'Dues and payments' })).toHaveAttribute('href', `/dues/${ID}`);
    first.unmount();
    const t = fakeServer({ 'GET /api/v1/me': () => json(viewer), [`GET /api/v1/flats/${ID}`]: () => json(flat) });
    renderApp(<FlatScreen id={ID} />, { fetch: t.fetch });
    await screen.findByTestId('flat-label');
    expect(screen.queryByRole('link', { name: 'Dues and payments' })).not.toBeInTheDocument();
  });

  it('shows no Bills link without BILLS_VIEW', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(viewer), [`GET /api/v1/flats/${ID}`]: () => json(flat) });
    renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    await screen.findByTestId('flat-label');
    expect(screen.queryByRole('link', { name: 'Bills' })).not.toBeInTheDocument();
  });

  it('says so when the flat does not exist', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      [`GET /api/v1/flats/${ID}`]: () => problem(404, 'NOT_FOUND'),
    });
    renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    expect(await screen.findByText('This flat does not exist.')).toBeInTheDocument();
  });

  it('deletes after the confirmation with the version it saw, and goes back to the list', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      [`GET /api/v1/flats/${ID}`]: () => json(flat),
      [`DELETE /api/v1/flats/${ID}`]: () => new Response(null, { status: 204 }),
    });
    renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Delete flat' }));
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Delete flat' }));
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/flats'));
  });

  it('explains why a flat with history cannot be deleted', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      [`GET /api/v1/flats/${ID}`]: () => json(flat),
      [`DELETE /api/v1/flats/${ID}`]: () => problem(409, 'FLAT_HAS_HISTORY'),
    });
    renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Delete flat' }));
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Delete flat' }));
    expect(await screen.findByText('This flat has or had residents, so it cannot be deleted.')).toBeInTheDocument();
  });
});
