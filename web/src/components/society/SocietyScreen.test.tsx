import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { SocietyScreen } from './SocietyScreen';

const base = ['PROFILE_OWN', 'SOCIETY_VIEW'];
const admin = { ...ME, permissions: [...base, 'SOCIETY_VIEW_TAX', 'SOCIETY_EDIT'] };
const committee = { ...ME, permissions: base };
const profile = {
  id: ME.society.id,
  name: 'Green Meadows Society',
  addressLine1: '12 Lake Road',
  city: 'Pune',
  stateCode: 'MH',
  pinCode: '411001',
  pan: 'ABCDE1234F',
  areaBasis: 'CARPET',
  profileComplete: true,
  version: 5,
};

describe('society profile (S-10, AC-2.1 to 2.3)', () => {
  it('shows the profile with the state by name and the tax numbers to somebody who may see them', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/society': () => json(profile) });
    renderApp(<SocietyScreen />, { fetch: s.fetch });
    expect(await screen.findByTestId('society-profile-name')).toHaveTextContent('Green Meadows Society');
    expect(screen.getByText('12 Lake Road, Pune, Maharashtra, 411001')).toBeInTheDocument();
    expect(screen.getByText('ABCDE1234F')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Edit profile' })).toBeInTheDocument();
  });

  it('hides PAN and GSTIN and the edit button from a committee member', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(committee),
      'GET /api/v1/society': () => json({ ...profile, pan: undefined }),
    });
    renderApp(<SocietyScreen />, { fetch: s.fetch });
    await screen.findByTestId('society-profile-name');
    expect(screen.queryByText('PAN')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Edit profile' })).not.toBeInTheDocument();
  });

  it('tells the admin when the address is not complete', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/society': () =>
        json({ ...profile, profileComplete: false, addressLine1: '', city: '', stateCode: undefined, pinCode: '' }),
    });
    renderApp(<SocietyScreen />, { fetch: s.fetch });
    expect(await screen.findByText(/The profile is not complete/)).toBeInTheDocument();
    expect(screen.getByText('Address').parentElement).toHaveTextContent('Not given'); // it was empty (B-133)
  });

  it('checks the fields, then saves with the version it saw and shows the result', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/society': () => json(profile),
      'PUT /api/v1/society': () => json({ ...profile, city: 'Mumbai', version: 6 }),
    });
    renderApp(<SocietyScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Edit profile' }));
    const pin = screen.getByLabelText('PIN code');
    await userEvent.clear(pin);
    await userEvent.type(pin, '011001');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText(/Enter a 6-digit PIN code/)).toBeInTheDocument();
    expect(s.count('PUT /api/v1/society')).toBe(0);
    await userEvent.clear(pin);
    await userEvent.type(pin, '400001');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('The society profile is saved.')).toBeInTheDocument();
    const body = s.calls.find((c) => c.key === 'PUT /api/v1/society')!.body as Record<string, unknown>;
    expect(body).toMatchObject({ pinCode: '400001', stateCode: 'MH', version: 5, pan: 'ABCDE1234F' });
    expect(body).not.toHaveProperty('gstin');
  });

  it('shows a version conflict as a message, not as a crash', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/society': () => json(profile),
      'PUT /api/v1/society': () => problem(409, 'CONCURRENT_MODIFICATION'),
    });
    renderApp(<SocietyScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Edit profile' }));
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() =>
      expect(screen.getByText('Someone changed this. Please reload and try again.')).toBeInTheDocument(),
    );
  });
});
