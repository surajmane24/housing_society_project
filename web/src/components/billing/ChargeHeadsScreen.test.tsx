import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { ChargeHeadsScreen } from './ChargeHeadsScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLING_MANAGE', 'BILLS_VIEW'] };
const page = (items: unknown[]) => ({ items, page: 0, size: 100, totalItems: items.length });
const heads = [
  {
    id: 'h1',
    name: 'Maintenance',
    method: 'PER_SQFT',
    appliesTo: 'ALL_FLATS',
    active: true,
    displayOrder: 10,
    version: 1,
    currentRate: { residentialRate: '2.75', commercialRate: '5.00', effectiveFrom: '2026-12' },
    nextRate: { residentialRate: '3.00', effectiveFrom: '2027-01' },
  },
  {
    id: 'h2',
    name: 'Parking',
    method: 'PER_UNIT',
    appliesTo: 'SELECTED_FLATS',
    active: false,
    displayOrder: 20,
    version: 1,
    selectedFlatCount: 3,
    currentRate: { unitRate: '500.00', effectiveFrom: '2026-12' },
  },
];

describe('charge heads (S-20, AC-5.1)', () => {
  it('lists name, method, current rate, applies to, next rate and status', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/charge-heads': () => json(page(heads)) });
    renderApp(<ChargeHeadsScreen />, { fetch: s.fetch });
    expect(await screen.findByRole('link', { name: 'Open charge head Maintenance' })).toHaveAttribute(
      'href',
      '/billing/heads/h1',
    );
    expect(screen.getAllByText('Residential ₹2.75 · Commercial ₹5.00').length).toBeGreaterThan(0);
    expect(screen.getAllByText('from January 2027: Residential ₹3.00').length).toBeGreaterThan(0);
    expect(screen.getAllByText('₹500.00 per unit').length).toBeGreaterThan(0);
    expect(screen.getAllByText(/Selected flats \(3 flats\)/).length).toBeGreaterThan(0);
    expect(screen.getAllByText('Inactive').length).toBeGreaterThan(0);
    expect(screen.getByRole('link', { name: 'Add head' })).toHaveAttribute('href', '/billing/heads/new');
  });

  it('asks the server for active heads only when the filter says so', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/charge-heads': () => json(page(heads)) });
    renderApp(<ChargeHeadsScreen />, { fetch: s.fetch });
    await screen.findByText('Maintenance');
    await userEvent.selectOptions(screen.getByLabelText('Status'), 'active');
    await screen.findByText('Maintenance');
    const urls = (s.fetch as unknown as { mock: { calls: [Request][] } }).mock.calls.map(([r]) => r.url);
    expect(urls.some((u) => u.includes('/charge-heads') && u.includes('active=true'))).toBe(true);
  });

  it('says there are no heads yet', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/charge-heads': () => json(page([])) });
    renderApp(<ChargeHeadsScreen />, { fetch: s.fetch });
    expect(await screen.findByText('No charge heads yet. Add the first one.')).toBeInTheDocument();
  });
});
