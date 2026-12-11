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

  it('the People screen opens for an admin', async () => {
    await renderApp(<PeopleScreen />, { fetch: asServer(ME).fetch });
    expect(await screen.findByTestId('people-title')).toBeTruthy();
  });
});
