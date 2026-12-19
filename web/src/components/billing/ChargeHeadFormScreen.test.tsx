import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp, router } from '@/test/renderApp';
import { ChargeHeadFormScreen } from './ChargeHeadFormScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLING_MANAGE', 'BILLS_VIEW'] };
const created = { id: 'h9', name: 'Maintenance', version: 0 };

describe('charge head form (S-21, AC-5.2 to 5.5, 5.8)', () => {
  it('creates a Per sq.ft head with its two rates and opens it', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/charge-heads': () => json(created, 201),
    });
    renderApp(<ChargeHeadFormScreen />, { fetch: s.fetch });
    await userEvent.type(await screen.findByLabelText('Name'), 'Maintenance');
    await userEvent.selectOptions(screen.getByLabelText('Method'), 'PER_SQFT');
    await userEvent.type(screen.getByLabelText('Residential rate (₹)'), '2.75');
    await userEvent.type(screen.getByLabelText('Commercial rate (₹)'), '5.00');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    await screen.findByRole('button', { name: 'Save' });
    expect(router.push).toHaveBeenCalledWith('/billing/heads/h9');
    const body = s.calls.find((c) => c.key === 'POST /api/v1/charge-heads')!.body;
    expect(body).toEqual({
      name: 'Maintenance',
      method: 'PER_SQFT',
      appliesTo: 'ALL_FLATS',
      displayOrder: 10,
      rate: { residentialRate: '2.75', commercialRate: '5.00' },
    });
  });

  it('asks for a rate and refuses a rate out of range, sending nothing', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/charge-heads': () => json(created, 201),
    });
    renderApp(<ChargeHeadFormScreen />, { fetch: s.fetch });
    await userEvent.type(await screen.findByLabelText('Name'), 'Sinking fund');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Enter at least one rate')).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Method'), 'PER_SQFT');
    await userEvent.type(screen.getByLabelText('Residential rate (₹)'), '5000');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText(/Enter a rate from/)).toBeInTheDocument();
    expect(s.count('POST /api/v1/charge-heads')).toBe(0);
  });

  it('Per unit shows one unit rate, needs Selected flats; Rented only shows the legal hint', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin) });
    renderApp(<ChargeHeadFormScreen />, { fetch: s.fetch });
    await userEvent.selectOptions(await screen.findByLabelText('Method'), 'PER_UNIT');
    expect(screen.getByLabelText('Rate per unit (₹)')).toBeInTheDocument();
    expect(screen.queryByLabelText('Residential rate (₹)')).not.toBeInTheDocument();
    expect(screen.getByLabelText('Applies to')).toHaveValue('SELECTED_FLATS');
    await userEvent.selectOptions(screen.getByLabelText('Method'), 'FIXED_PER_FLAT');
    await userEvent.selectOptions(screen.getByLabelText('Applies to'), 'RENTED_FLATS');
    expect(screen.getByText(/does not check the legal limit/)).toBeInTheDocument();
  });

  it('a head that is on bills keeps its method (disabled, with the reason) and saves without a rate', async () => {
    const head = {
      id: 'h1',
      name: 'Maintenance',
      method: 'PER_SQFT',
      appliesTo: 'ALL_FLATS',
      displayOrder: 10,
      onBills: true,
      version: 4,
      currentRate: { residentialRate: '2.75', effectiveFrom: '2026-12' },
    };
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/charge-heads/h1': () => json(head),
      'PUT /api/v1/charge-heads/h1': () => json(head),
    });
    renderApp(<ChargeHeadFormScreen id="h1" />, { fetch: s.fetch });
    expect(await screen.findByLabelText('Method')).toBeDisabled();
    expect(screen.getByText('Used on bills, so the method cannot be changed.')).toBeInTheDocument();
    expect(screen.queryByLabelText('Residential rate (₹)')).not.toBeInTheDocument();
    const name = screen.getByLabelText('Name');
    await userEvent.clear(name);
    await userEvent.type(name, 'Maintenance charge');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    await screen.findByRole('button', { name: 'Save' });
    const body = s.calls.find((c) => c.key === 'PUT /api/v1/charge-heads/h1')!.body as Record<string, unknown>;
    expect(body).toMatchObject({ name: 'Maintenance charge', version: 4, method: 'PER_SQFT' });
    expect(body).not.toHaveProperty('rate');
  });
});
