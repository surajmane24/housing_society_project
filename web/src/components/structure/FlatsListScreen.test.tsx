import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { FlatsListScreen } from './FlatsListScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'FLATS_VIEW', 'FLATS_EDIT'] };
const viewer = { ...ME, permissions: ['PROFILE_OWN', 'FLATS_VIEW'] };
const flat = (extra: Record<string, unknown> = {}) => ({
  id: '00000000-0000-4000-8000-000000000201',
  label: 'A-302',
  wingId: '00000000-0000-4000-8000-000000000005',
  floor: 3,
  type: 'TWO_BHK',
  use: 'RESIDENTIAL',
  area: '850.50',
  occupancy: 'VACANT',
  agreementExpired: false,
  version: 1,
  ...extra,
});
const page = (items: unknown[]) => ({ items, page: 0, size: 20, totalItems: items.length });
const wings = page([
  { id: '00000000-0000-4000-8000-000000000005', code: 'A', flatCount: 1, occupiedFlatCount: 0, version: 0 },
]);

describe('flats list (S-12, AC-4.4)', () => {
  it('shows label, type, the area with its unit and the occupancy, with a link to the flat', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flats': () =>
        json(page([flat(), flat({ id: 'x2', label: 'B-1', agreementExpired: true, occupancy: 'RENTED' })])),
      'GET /api/v1/wings': () => json(wings),
    });
    renderApp(<FlatsListScreen />, { fetch: s.fetch });
    const link = await screen.findByRole('link', { name: 'Open flat A-302' });
    expect(link).toHaveAttribute('href', '/flats/00000000-0000-4000-8000-000000000201');
    expect(screen.getAllByText('850.50 sq.ft').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Agreement expired')[0]).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Add flat' })).toHaveAttribute('href', '/flats/new');
  });

  it('offers "Add flat" only to somebody who may edit, and sends the filters as they are typed', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/flats': () => json(page([flat()])),
      'GET /api/v1/wings': () => json(wings),
    });
    renderApp(<FlatsListScreen />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Open flat A-302' });
    expect(screen.queryByRole('link', { name: 'Add flat' })).not.toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Type'), 'SHOP');
    await waitFor(() =>
      expect(s.fetch).toHaveBeenCalledWith(expect.objectContaining({ url: expect.stringContaining('type=SHOP') })),
    );
  });

  it('sends the admin to the wings first when there is no wing yet', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flats': () => json(page([])),
      'GET /api/v1/wings': () => json(page([])),
    });
    renderApp(<FlatsListScreen />, { fetch: s.fetch });
    expect(await screen.findByText('Add a wing first, then you can add flats.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Go to wings' })).toHaveAttribute('href', '/wings');
    expect(screen.queryByRole('link', { name: 'Add flat' })).not.toBeInTheDocument();
  });

  it('exports the flats of the filters, offers Import and Export by permission (AC-12.1)', async () => {
    URL.createObjectURL = vi.fn(() => 'blob:x');
    URL.revokeObjectURL = vi.fn();
    const withRights = { ...admin, permissions: [...admin.permissions, 'FLATS_IMPORT', 'FLATS_EXPORT'] };
    const s = fakeServer({
      'GET /api/v1/me': () => json(withRights),
      'GET /api/v1/flats': () => json(page([flat()])),
      'GET /api/v1/wings': () => json(wings),
      'GET /api/v1/flats/export': () =>
        new Response('x', { status: 200, headers: { 'content-disposition': 'attachment; filename=flats.xlsx' } }),
    });
    renderApp(<FlatsListScreen />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Open flat A-302' });
    expect(screen.getByRole('link', { name: 'Import' })).toHaveAttribute('href', '/flats/import');
    await userEvent.selectOptions(screen.getByLabelText('Type'), 'SHOP');
    await userEvent.click(screen.getByRole('button', { name: 'Export' }));
    await waitFor(() => expect(URL.createObjectURL).toHaveBeenCalled());
    expect(s.fetch).toHaveBeenCalledWith(
      expect.objectContaining({ url: expect.stringMatching(/flats\/export\?.*type=SHOP/) }),
    );
  });

  it('shows no Import and no Export to somebody without the rights', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/flats': () => json(page([flat()])),
      'GET /api/v1/wings': () => json(wings),
    });
    renderApp(<FlatsListScreen />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Open flat A-302' });
    expect(screen.queryByRole('link', { name: 'Import' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Export' })).not.toBeInTheDocument();
  });
});
