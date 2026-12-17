import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp, router } from '@/test/renderApp';
import { FlatFormScreen } from './FlatFormScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'FLATS_VIEW', 'FLATS_EDIT'] };
const WING = '00000000-0000-4000-8000-000000000005';
const wings = {
  items: [{ id: WING, code: 'A', flatCount: 1, occupiedFlatCount: 0, version: 0 }],
  page: 0,
  size: 100,
  totalItems: 1,
};
const saved = {
  id: '00000000-0000-4000-8000-000000000201',
  label: 'A-302',
  wing: { id: WING, code: 'A' },
  number: '302',
  floor: 3,
  type: 'SHOP',
  use: 'COMMERCIAL',
  area: '850.50',
  areaBasis: 'CARPET',
  ownerLivesHere: true,
  occupancy: 'VACANT',
  hasHistory: false,
  version: 4,
};

async function fill(values: { wing?: string; number: string; floor: string; area: string }) {
  await screen.findByRole('option', { name: 'A' }, { timeout: 8000 });
  await userEvent.selectOptions(screen.getByLabelText('Wing'), values.wing ?? WING);
  await userEvent.type(screen.getByLabelText('Flat number'), values.number);
  await userEvent.type(screen.getByLabelText('Floor'), values.floor);
  await userEvent.type(screen.getByLabelText('Area (sq.ft)'), values.area);
}

describe('flat form (S-12, AC-4.1 to 4.3)', () => {
  it('fills the use from the type, and sends the flat as numbers and text of the API', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/wings': () => json(wings),
      'POST /api/v1/flats': () => json(saved, 201),
    });
    renderApp(<FlatFormScreen />, { fetch: s.fetch });
    await fill({ number: '302', floor: '3', area: '850.50' });
    await userEvent.selectOptions(screen.getByLabelText('Type'), 'SHOP');
    expect(screen.getByLabelText('Use')).toHaveValue('COMMERCIAL');
    await userEvent.click(screen.getByRole('button', { name: 'Save flat' }));
    await waitFor(() => expect(s.count('POST /api/v1/flats')).toBe(1), { timeout: 5000 });
    expect(s.calls.find((c) => c.key === 'POST /api/v1/flats')!.body).toEqual({
      wingId: WING,
      number: '302',
      floor: 3,
      type: 'SHOP',
      use: 'COMMERCIAL',
      area: '850.50',
      ownerLivesHere: true,
    });
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/flats/00000000-0000-4000-8000-000000000201'), {
      timeout: 5000,
    });
  });

  it.each([
    ['A 302', '3', '850', 'Use 1 to 10 letters or digits, with / or - inside, and no spaces'],
    ['302', '201', '850', 'Enter a whole number from -3 to 200'],
    ['302', '3', '0', 'Enter the area in square feet'],
    ['302', '3', '850.255', 'Enter the area in square feet'],
  ])('refuses number %j, floor %j, area %j before anything is sent', async (number, floor, area, text) => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/wings': () => json(wings) });
    renderApp(<FlatFormScreen />, { fetch: s.fetch });
    await fill({ number, floor, area });
    await userEvent.click(screen.getByRole('button', { name: 'Save flat' }));
    expect((await screen.findAllByText(new RegExp(text))).length).toBeGreaterThan(0);
    expect(s.count('POST /api/v1/flats')).toBe(0);
  });

  it('shows "already used" at the number when the server says the number is taken', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/wings': () => json(wings),
      'POST /api/v1/flats': () =>
        problem(409, 'DUPLICATE_VALUE', {
          fieldErrors: [{ field: 'number', messageKey: 'validation.duplicate', message: 'x' }],
        }),
    });
    renderApp(<FlatFormScreen />, { fetch: s.fetch });
    await fill({ number: '302', floor: '3', area: '850' });
    await userEvent.click(screen.getByRole('button', { name: 'Save flat' }));
    expect(await screen.findByText('This value is already used')).toBeInTheDocument();
  });

  it('loads the flat to change, and sends the version it saw', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/wings': () => json(wings),
      'GET /api/v1/flats/00000000-0000-4000-8000-000000000201': () => json(saved),
      'PUT /api/v1/flats/00000000-0000-4000-8000-000000000201': () => json(saved),
    });
    renderApp(<FlatFormScreen id="00000000-0000-4000-8000-000000000201" />, { fetch: s.fetch });
    expect(await screen.findByRole('heading', { name: 'Edit flat A-302' })).toBeInTheDocument();
    await waitFor(() => expect(screen.getByLabelText('Flat number')).toHaveValue('302'));
    await userEvent.click(screen.getByRole('button', { name: 'Save flat' }));
    await waitFor(() => expect(s.count('PUT /api/v1/flats/00000000-0000-4000-8000-000000000201')).toBe(1));
    expect(s.calls.find((c) => c.key.startsWith('PUT'))!.body).toMatchObject({ version: 4, area: '850.50', floor: 3 });
  });
});
