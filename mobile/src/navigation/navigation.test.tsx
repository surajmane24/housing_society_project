import { act, screen, waitFor } from '@testing-library/react-native';
import { renderRouter } from 'expo-router/testing-library';
import { fakeServer, json, ME, problem } from '@/test/server';

import path from 'node:path';

const APP_DIR = path.resolve(__dirname, '..', '..', 'app');

// The real app folder: the guards of the root layout and of the (app) layout decide what can be opened (AC-2.7, 5.6).
const mockSecure = new Map<string, string>();
jest.mock('expo-secure-store', () => ({
  WHEN_UNLOCKED_THIS_DEVICE_ONLY: 'x',
  getItemAsync: async (k: string) => mockSecure.get(k) ?? null,
  setItemAsync: async (k: string, v: string) => void mockSecure.set(k, v),
  deleteItemAsync: async (k: string) => void mockSecure.delete(k),
}));

const renewOk = {
  'POST /api/v1/auth/refresh': () =>
    json({ accessToken: 'a', expiresInSeconds: 600, personId: ME.personId, refreshToken: 'r2' }),
};

async function open(routes: Record<string, () => Response>, path = '/') {
  const server = fakeServer(routes);
  global.fetch = server.fetch;
  await renderRouter(APP_DIR, { initialUrl: path });
  return server;
}

describe('navigation guards (AC-2.7, 3.2, 5.6)', () => {
  beforeEach(() => mockSecure.clear());

  it('without a stored token only the login screen can be opened, whatever the address', async () => {
    await open({}, '/profile');
    expect(await screen.findByTestId('mobile-input')).toBeTruthy();
    expect(screen.queryByTestId('profile-name')).toBeNull();
  });

  it('with a token the renewal succeeds and the home screen opens', async () => {
    mockSecure.set('hsp.refreshToken', 'r1');
    await open({ ...renewOk, 'GET /api/v1/me': () => json(ME) });
    expect((await screen.findByTestId('greeting')).props.children).toBe('Hello, Asha Patil');
    expect(mockSecure.get('hsp.refreshToken')).toBe('r2');
  });

  it('a refused token (session ended) leads to the login screen with "Please log in again"', async () => {
    mockSecure.set('hsp.refreshToken', 'old');
    await open({ 'POST /api/v1/auth/refresh': () => problem(401, 'UNAUTHORIZED') });
    expect(await screen.findByText('Please log in again.')).toBeTruthy();
    expect(mockSecure.has('hsp.refreshToken')).toBe(false);
  });

  it('an invited person sees only the welcome step, also when another screen is asked for (AC-5.6)', async () => {
    mockSecure.set('hsp.refreshToken', 'r1');
    await open({ ...renewOk, 'GET /api/v1/me': () => json({ ...ME, status: 'INVITED' }) }, '/profile');
    expect(await screen.findByTestId('privacy-note')).toBeTruthy();
    expect(screen.queryByTestId('profile-name')).toBeNull();
  });

  it('no network at start: the person is not logged out and can try again (E-2)', async () => {
    mockSecure.set('hsp.refreshToken', 'r1');
    let up = false;
    const server = fakeServer({ ...renewOk, 'GET /api/v1/me': () => json(ME) });
    global.fetch = (async (input: Request) => {
      if (!up) throw new TypeError('Network request failed');
      return server.fetch(input);
    }) as typeof fetch;
    await renderRouter(APP_DIR, { initialUrl: '/' });
    expect(await screen.findByText(/cannot be reached/)).toBeTruthy();
    expect(mockSecure.get('hsp.refreshToken')).toBe('r1');
    up = true;
    await act(
      async () =>
        screen.getByLabelText('Try again').props.onClick?.() ?? screen.getByLabelText('Try again').props.onPress?.(),
    );
    await waitFor(() => expect(screen.getByTestId('greeting')).toBeTruthy());
  });
});
