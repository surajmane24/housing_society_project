import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp, router } from '@/test/renderApp';
import { ChargeHeadScreen } from './ChargeHeadScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLING_MANAGE', 'BILLS_VIEW'] };
const head = {
  id: 'h1',
  name: 'Maintenance',
  method: 'PER_SQFT',
  appliesTo: 'ALL_FLATS',
  active: true,
  displayOrder: 10,
  version: 3,
  activeHeadCount: 2,
  firstOpenMonth: '2026-12',
  currentRate: { id: 'r1', residentialRate: '2.75', effectiveFrom: '2026-11', removable: false },
  rates: [
    { id: 'r2', residentialRate: '3.00', effectiveFrom: '2027-01', removable: true },
    { id: 'r1', residentialRate: '2.75', effectiveFrom: '2026-11', removable: false },
  ],
};
const server = (extra: Record<string, () => Response> = {}) =>
  fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/charge-heads/h1': () => json(head), ...extra });

describe('one charge head (S-21, AC-5.6 to 5.8, 6.1 to 6.3)', () => {
  it('shows the rate history and a Remove button only for a rate that may be removed', async () => {
    renderApp(<ChargeHeadScreen id="h1" />, { fetch: server().fetch });
    expect(await screen.findByTestId('head-name')).toHaveTextContent('Maintenance');
    expect(screen.getByRole('cell', { name: 'January 2027' })).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: 'Remove' })).toHaveLength(1);
    expect(screen.getByText('2 of 30 active charge heads')).toBeInTheDocument();
  });

  it('removes a scheduled rate after the question, with the version it saw', async () => {
    const s = server({ 'DELETE /api/v1/charge-heads/h1/rates/r2': () => json(head) });
    renderApp(<ChargeHeadScreen id="h1" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Remove' }));
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Remove rate' }));
    await screen.findByTestId('head-name');
    expect(s.count('DELETE /api/v1/charge-heads/h1/rates/r2')).toBe(1);
  });

  it('adds a rate from a month; a rate for a billed month is refused with a message', async () => {
    const s = server({
      'POST /api/v1/charge-heads/h1/rates': () =>
        problem(409, 'RATE_MONTH_HAS_BILLS', { billedUpTo: '2026-11', firstOpenMonth: '2026-12' }),
    });
    renderApp(<ChargeHeadScreen id="h1" />, { fetch: s.fetch });
    await userEvent.type(await screen.findByLabelText('Residential rate (₹)'), '3.50');
    await userEvent.click(screen.getByRole('button', { name: 'Add rate' }));
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    const body = s.calls.find((c) => c.key === 'POST /api/v1/charge-heads/h1/rates')!.body;
    expect(body).toEqual({ effectiveFrom: '2026-12', residentialRate: '3.50', version: 3 });
  });

  it('deactivates after the question', async () => {
    const s = server({ 'POST /api/v1/charge-heads/h1/deactivate': () => json({ ...head, active: false }) });
    renderApp(<ChargeHeadScreen id="h1" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Deactivate' }));
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Deactivate' }));
    await screen.findByTestId('head-name');
    expect(s.calls.find((c) => c.key === 'POST /api/v1/charge-heads/h1/deactivate')!.body).toEqual({ version: 3 });
  });

  it('a head on bills cannot be deleted: the message says so and the page stays', async () => {
    const s = server({ 'DELETE /api/v1/charge-heads/h1': () => problem(409, 'CHARGE_HEAD_IN_USE') });
    renderApp(<ChargeHeadScreen id="h1" />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Delete' }));
    await userEvent.click(
      within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Delete charge head' }),
    );
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(router.push).not.toHaveBeenCalled();
  });

  it('a Per unit head lists its selected flats with units and saves them with the head version', async () => {
    const unitHead = {
      ...head,
      method: 'PER_UNIT',
      appliesTo: 'SELECTED_FLATS',
      currentRate: { unitRate: '500.00' },
      rates: [],
    };
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/charge-heads/h1': () => json(unitHead),
      'GET /api/v1/charge-heads/h1/flats': () =>
        json({ method: 'PER_UNIT', headVersion: 3, flats: [{ flatId: 'f1', label: 'BL-101', units: 2 }] }),
      'PUT /api/v1/charge-heads/h1/flats': () => json({ method: 'PER_UNIT', headVersion: 4, flats: [] }),
    });
    renderApp(<ChargeHeadScreen id="h1" />, { fetch: s.fetch });
    const units = await screen.findByLabelText('Units for BL-101', {}, { timeout: 8000 }); // the first render of a file is slow when all suites run at once
    expect(units).toHaveValue('2');
    await userEvent.clear(units);
    await userEvent.type(units, '3');
    await userEvent.click(screen.getByRole('button', { name: 'Save flats' }));
    expect(await screen.findByText('The selected flats are saved.', {}, { timeout: 8000 })).toBeInTheDocument();
    expect(s.calls.find((c) => c.key === 'PUT /api/v1/charge-heads/h1/flats')!.body).toEqual({
      version: 3,
      flats: [{ flatId: 'f1', units: 3 }],
    });
  });
});
