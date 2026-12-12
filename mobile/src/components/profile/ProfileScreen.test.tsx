import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { Alert } from 'react-native';
import { fakeServer, json, ME } from '@/test/server';
import { renderApp } from '@/test/renderApp';
import { ProfileScreen } from './ProfileScreen';

jest.mock('expo-router', () => ({ useRouter: () => ({ push: jest.fn() }) }));

const me = { 'GET /api/v1/me': () => json({ ...ME, email: 'asha@example.test', flatLabels: ['A-302'] }) };
const refresh = {
  'POST /api/v1/auth/refresh': () =>
    json({ accessToken: 'a', expiresInSeconds: 600, personId: ME.personId, refreshToken: 'r2' }),
};

describe('profile screen (AC-7.1, 2.4, 2.5)', () => {
  it('shows the own data', async () => {
    await renderApp(<ProfileScreen />, { fetch: fakeServer(me).fetch });
    expect((await screen.findByTestId('profile-name')).props.children).toBe('Asha Patil');
    expect(screen.getByTestId('profile-mobile').props.children).toBe('+919000000101');
    expect(screen.getByText('asha@example.test')).toBeTruthy();
    expect(screen.getByText('A-302')).toBeTruthy();
    expect(screen.getByText('Society Admin')).toBeTruthy();
  });

  it('logs out through the API, ends the session and removes the token from the protected store', async () => {
    const server = fakeServer({
      ...me,
      ...refresh,
      'POST /api/v1/auth/logout': () => new Response(null, { status: 204 }),
    });
    const { session, store } = await renderApp(<ProfileScreen />, {
      fetch: server.fetch,
      refreshToken: 'r1',
      start: true,
    });
    expect(store.value()).toBe('r2');
    await act(async () => fireEvent.press(await screen.findByTestId('logout')));
    await waitFor(() => expect(session.getState()).toEqual({ status: 'signedOut', reason: 'loggedOut' }));
    expect(server.count('POST /api/v1/auth/logout')).toBe(1);
    expect(store.value()).toBeNull();
    expect(session.getAccessToken()).toBeNull();
  });

  it('when the server cannot be reached the person stays signed in and is told so (design 6.2)', async () => {
    const base = fakeServer({ ...me, ...refresh });
    const fetch = (async (request: Request) => {
      if (request.url.endsWith('/auth/logout')) throw new TypeError('Network request failed');
      return base.fetch(request);
    }) as typeof globalThis.fetch;
    const { session, store } = await renderApp(<ProfileScreen />, { fetch, refreshToken: 'r1', start: true });
    await act(async () => fireEvent.press(await screen.findByTestId('logout')));
    expect(await screen.findByText(/Could not log out because the server cannot be reached/)).toBeTruthy();
    expect(session.getState().status).toBe('signedIn');
    expect(store.value()).toBe('r2');
  });

  it('"Log out of all devices" asks first and then ends every session (AC-2.5)', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => undefined);
    const server = fakeServer({
      ...me,
      ...refresh,
      'POST /api/v1/auth/logout-all': () => new Response(null, { status: 204 }),
    });
    const { session } = await renderApp(<ProfileScreen />, { fetch: server.fetch, refreshToken: 'r1', start: true });
    await act(async () => fireEvent.press(await screen.findByTestId('logout-all')));
    expect(alert).toHaveBeenCalledTimes(1);
    expect(server.count('POST /api/v1/auth/logout-all')).toBe(0);
    const buttons = alert.mock.calls[0]![2]!;
    await act(async () => buttons.find((b) => b.style === 'destructive')!.onPress!());
    await waitFor(() => expect(session.getState().status).toBe('signedOut'));
    expect(server.count('POST /api/v1/auth/logout-all')).toBe(1);
    alert.mockRestore();
  });

  describe('edit (AC-7.2, 7.4, 7.5)', () => {
    it('saves name, email and language with the version and shows the new values', async () => {
      let saved = false;
      const server = fakeServer({
        'GET /api/v1/me': () =>
          json(
            saved
              ? { ...ME, name: 'Asha P', email: 'a@b.in', language: 'hi', version: 4 }
              : { ...ME, email: 'old@b.in' },
          ),
        'PUT /api/v1/me': () => {
          saved = true;
          return json({ ...ME, name: 'Asha P', email: 'a@b.in', language: 'hi', version: 4 });
        },
      });
      await renderApp(<ProfileScreen />, { fetch: server.fetch });
      await fireEvent.press(await screen.findByTestId('profile-edit'));
      await fireEvent.changeText(await screen.findByTestId('profile-edit-name'), 'Asha P');
      await fireEvent.changeText(screen.getByTestId('profile-edit-email'), 'a@b.in');
      await fireEvent.press(screen.getByTestId('profile-edit-save'));
      await waitFor(() => expect(screen.getByTestId('profile-name').props.children).toBe('Asha P'));
      expect(server.calls.find((c) => c.key === 'PUT /api/v1/me')!.body).toEqual({
        name: 'Asha P',
        email: 'a@b.in',
        language: 'en',
        version: 3,
      });
      expect(screen.queryByTestId('profile-edit-form')).toBeNull();
    });

    it('shows an error on the field and sends nothing for an empty name or a bad email', async () => {
      const server = fakeServer({ ...me, 'PUT /api/v1/me': () => json(ME) });
      await renderApp(<ProfileScreen />, { fetch: server.fetch });
      await fireEvent.press(await screen.findByTestId('profile-edit'));
      await fireEvent.changeText(await screen.findByTestId('profile-edit-name'), '');
      await fireEvent.changeText(screen.getByTestId('profile-edit-email'), 'nope');
      await fireEvent.press(screen.getByTestId('profile-edit-save'));
      expect(await screen.findByTestId('profile-edit-name-error')).toBeTruthy();
      expect(await screen.findByText('Enter a valid email address')).toBeTruthy();
      expect(server.count('PUT /api/v1/me')).toBe(0);
    });

    it('has no field for the number, roles or flat (AC-7.4) and shows the hint', async () => {
      await renderApp(<ProfileScreen />, { fetch: fakeServer(me).fetch });
      await fireEvent.press(await screen.findByTestId('profile-edit'));
      expect(await screen.findByTestId('profile-edit-form')).toBeTruthy();
      expect(screen.queryByLabelText('Flat')).toBeNull();
      expect(screen.getByText('To change your mobile number, ask a Society Admin.')).toBeTruthy();
    });
  });
});
