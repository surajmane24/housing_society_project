import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { WingsScreen } from './WingsScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'FLATS_VIEW', 'FLATS_EDIT'] };
const viewer = { ...ME, permissions: ['PROFILE_OWN', 'FLATS_VIEW'] };
const wing = (code: string, flats = 0) => ({
  id: `00000000-0000-4000-8000-00000000000${code.charCodeAt(0) % 10}`,
  code,
  name: `Wing ${code}`,
  flatCount: flats,
  occupiedFlatCount: 0,
  version: 2,
});
const page = (items: unknown[]) => ({ items, page: 0, size: 20, totalItems: items.length });

describe('wings (S-11, AC-3.1 to 3.4)', () => {
  it('lists the wings with the number of flats and hides the actions from somebody who may only look', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(viewer),
      'GET /api/v1/wings': () => json(page([wing('A', 3)])),
    });
    renderApp(<WingsScreen />, { fetch: s.fetch });
    expect(await screen.findByText('Wing A')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Add wing' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Delete/ })).not.toBeInTheDocument();
  });

  it('adds a wing and shows the "already used" answer of the server at the code field', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/wings': () => json(page([wing('A')])),
      'POST /api/v1/wings': () =>
        problem(409, 'DUPLICATE_VALUE', {
          fieldErrors: [{ field: 'code', messageKey: 'validation.duplicate', message: 'x' }],
        }),
    });
    renderApp(<WingsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Add wing' }));
    await userEvent.type(screen.getByLabelText('Wing code'), 'a');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('This value is already used')).toBeInTheDocument();
    expect(s.count('POST /api/v1/wings')).toBe(1);
  });

  it('refuses a code with a space before it is sent', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/wings': () => json(page([])) });
    renderApp(<WingsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Add wing' }));
    await userEvent.type(screen.getByLabelText('Wing code'), 'A B');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText(/Use 1 to 10 letters or digits, no spaces/)).toBeInTheDocument();
    expect(s.count('POST /api/v1/wings')).toBe(0);
  });

  it('asks before a new code is saved for a wing that has flats, and sends nothing when the admin cancels', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/wings': () => json(page([wing('A', 12)])),
      'PUT /api/v1/wings/00000000-0000-4000-8000-000000000005': () => json(wing('B', 12)),
    });
    renderApp(<WingsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Edit A' }));
    const code = screen.getByLabelText('Wing code');
    await userEvent.clear(code);
    await userEvent.type(code, 'B');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    const dialog = await screen.findByRole('alertdialog');
    expect(
      within(dialog).getByText(/Flats in this wing: 12\. Their labels change from A-… to B-…/),
    ).toBeInTheDocument();
    await userEvent.click(within(dialog).getByRole('button', { name: 'Cancel' }));
    expect(s.count('PUT /api/v1/wings/00000000-0000-4000-8000-000000000005')).toBe(0);
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    await userEvent.click(
      within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Change the code' }),
    );
    await waitFor(() => expect(s.count('PUT /api/v1/wings/00000000-0000-4000-8000-000000000005')).toBe(1));
    expect(s.calls.find((c) => c.key.startsWith('PUT'))!.body).toEqual({ code: 'B', name: 'Wing A', version: 2 });
  });

  it('does not ask when the code stays the same (only the name changes)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/wings': () => json(page([wing('A', 12)])),
      'PUT /api/v1/wings/00000000-0000-4000-8000-000000000005': () => json(wing('A', 12)),
    });
    renderApp(<WingsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Edit A' }));
    await userEvent.type(screen.getByLabelText('Wing name (optional)'), ' North');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(s.count('PUT /api/v1/wings/00000000-0000-4000-8000-000000000005')).toBe(1));
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
  });

  it('shows why a wing with flats cannot be deleted', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/wings': () => json(page([wing('A', 2)])),
      'DELETE /api/v1/wings/00000000-0000-4000-8000-000000000005': () => problem(409, 'WING_HAS_FLATS'),
    });
    renderApp(<WingsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Delete A' }));
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Delete wing' }));
    expect(await screen.findByText(/A wing that has flats cannot be deleted/)).toBeInTheDocument();
  });
});
