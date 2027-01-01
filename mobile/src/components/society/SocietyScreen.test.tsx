import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { fakeServer, json, ME, problem } from '@/test/server';
import { renderApp } from '@/test/renderApp';
import { SocietyScreen } from './SocietyScreen';

jest.setTimeout(30000);
jest.mock('expo-router', () => ({ useRouter: () => ({ push: jest.fn(), replace: jest.fn() }) }));

const base = ['PROFILE_OWN', 'SESSION_OWN', 'SOCIETY_VIEW'];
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

describe('society profile (S-10)', () => {
  it('shows the profile with the state by name and the tax numbers to somebody who may see them', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'GET /api/v1/society': () => json(profile) });
    await renderApp(<SocietyScreen />, { fetch: s.fetch, start: true });
    expect(await screen.findByText('12 Lake Road, Pune, Maharashtra, 411001', {}, { timeout: 8000 })).toBeOnTheScreen();
    expect(screen.getByText('ABCDE1234F')).toBeOnTheScreen();
    expect(screen.getByTestId('society-edit')).toBeOnTheScreen();
  });

  it('hides PAN, GSTIN and the edit button from a committee member', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(committee),
      'GET /api/v1/society': () => json({ ...profile, pan: undefined }),
    });
    await renderApp(<SocietyScreen />, { fetch: s.fetch, start: true });
    await screen.findByText('Green Meadows Society', {}, { timeout: 8000 });
    expect(screen.queryByText('PAN')).toBeNull();
    expect(screen.queryByTestId('society-edit')).toBeNull();
  });

  it('tells the admin when the address is not complete', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/society': () =>
        json({ ...profile, profileComplete: false, addressLine1: '', city: '', stateCode: undefined, pinCode: '' }),
    });
    await renderApp(<SocietyScreen />, { fetch: s.fetch, start: true });
    expect(await screen.findByText(/The profile is not complete/, {}, { timeout: 8000 })).toBeOnTheScreen();
    expect(screen.getByTestId('detail-address')).toHaveTextContent('AddressNot given'); // it was empty (B-133)
  });

  it('checks the fields, then saves with the version it saw', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/society': () => json(profile),
      'PUT /api/v1/society': () => json({ ...profile, pinCode: '400001', version: 6 }),
    });
    await renderApp(<SocietyScreen />, { fetch: s.fetch, start: true });
    await fireEvent.press(await screen.findByTestId('society-edit', {}, { timeout: 8000 }));
    await fireEvent.changeText(screen.getByTestId('society-pinCode'), '011001');
    await fireEvent.press(screen.getByTestId('society-save'));
    expect(await screen.findByTestId('society-pinCode-error')).toBeOnTheScreen();
    expect(s.count('PUT /api/v1/society')).toBe(0);
    await fireEvent.changeText(screen.getByTestId('society-pinCode'), '400001');
    await fireEvent.press(screen.getByTestId('society-save'));
    expect(await screen.findByText('The society profile is saved.')).toBeOnTheScreen();
    const body = s.calls.find((c) => c.key === 'PUT /api/v1/society')!.body as Record<string, unknown>;
    expect(body).toMatchObject({ pinCode: '400001', stateCode: 'MH', version: 5, pan: 'ABCDE1234F' });
    expect(body).not.toHaveProperty('gstin');
  });

  it('shows a version conflict as a message', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/society': () => json(profile),
      'PUT /api/v1/society': () => problem(409, 'CONCURRENT_MODIFICATION'),
    });
    await renderApp(<SocietyScreen />, { fetch: s.fetch, start: true });
    await fireEvent.press(await screen.findByTestId('society-edit', {}, { timeout: 8000 }));
    await fireEvent.press(screen.getByTestId('society-save'));
    await waitFor(() =>
      expect(screen.getByText('Someone changed this. Please reload and try again.')).toBeOnTheScreen(),
    );
  });
});
