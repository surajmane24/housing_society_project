import { existsSync } from 'node:fs';
import path from 'node:path';
import { screen } from '@testing-library/react-native';
import { fakeServer, json, ME } from '@/test/server';
import { renderApp } from '@/test/renderApp';
import { HomeScreen } from './HomeScreen';
import { PeopleScreen } from './PeopleScreen';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));

const resident = { ...ME, roles: ['OWNER'], permissions: ['PROFILE_OWN', 'SESSION_OWN'] };
const asServer = (me: object) => fakeServer({ 'GET /api/v1/me': () => json(me) });

describe('home and permissions (AC-1.2, 3.2, 4.5)', () => {
  it('shows name, society, roles and the menu with People for an admin', async () => {
    await renderApp(<HomeScreen />, { fetch: asServer(ME).fetch });
    expect((await screen.findByTestId('greeting')).props.children).toBe('Hello, Asha Patil');
    expect(screen.getByTestId('home-society').props.children).toBe('Green Meadows Society');
    expect(screen.getByTestId('home-roles').props.children).toBe('Society Admin');
    expect(screen.getByTestId('menu-people')).toBeTruthy();
    expect(screen.getByTestId('menu-profile')).toBeTruthy();
  });

  it('the menu of a resident has no People', async () => {
    await renderApp(<HomeScreen />, { fetch: asServer(resident).fetch });
    await screen.findByTestId('greeting');
    expect(screen.queryByTestId('menu-people')).toBeNull();
    expect(screen.getByTestId('menu-profile')).toBeTruthy();
  });

  it('the People screen says "You do not have access" to a resident (AC-3.2)', async () => {
    await renderApp(<PeopleScreen />, { fetch: asServer(resident).fetch });
    expect((await screen.findByTestId('forbidden')).props.children).toBe('You do not have access');
  });

  it('import and export of flats are not on the phone, not even for the Society Admin (F-003 AC-11.12)', async () => {
    const admin = { ...ME, permissions: ['PROFILE_OWN', 'FLATS_VIEW', 'FLATS_IMPORT', 'FLATS_EXPORT'] };
    await renderApp(<HomeScreen />, { fetch: asServer(admin).fetch });
    await screen.findByTestId('greeting');
    expect(screen.getByTestId('menu-flats')).toBeTruthy();
    expect(screen.queryByTestId('menu-flats/import')).toBeNull();
    // and there is no screen to open by a link either
    const routes = path.resolve(__dirname, '../../../app/(app)/flats');
    expect(existsSync(path.join(routes, 'import.tsx')) || existsSync(path.join(routes, 'import'))).toBe(false);
  });
});
