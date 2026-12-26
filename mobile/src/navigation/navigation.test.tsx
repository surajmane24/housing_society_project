import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { renderRouter } from 'expo-router/testing-library';
import { mine } from '@/components/complaints/complaintTestData';
import { wantedPage } from '@/navigation/wantedPage';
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
  beforeEach(() => {
    mockSecure.clear();
    wantedPage.forget();
  });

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

describe('the wanted page after login (AC-2.3, F-002/BUG-2)', () => {
  beforeEach(() => {
    mockSecure.clear();
    wantedPage.forget();
  });

  /** Types the number and the code on the real login screen. */
  async function logInOnScreen() {
    await act(async () => fireEvent.changeText(await screen.findByTestId('mobile-input'), '9876543210'));
    await act(async () => fireEvent.press(screen.getByTestId('send-code')));
    await act(async () => fireEvent.changeText(await screen.findByTestId('code-input'), '123456'));
    await act(async () => fireEvent.press(screen.getByTestId('submit-code')));
  }

  const otp = () =>
    json(
      {
        codeRequestId: '11111111-1111-4111-8111-111111111111',
        maskedMobile: '+91 ******3210',
        expiresInSeconds: 300,
        resendAfterSeconds: 60,
      },
      202,
    );

  /** A server whose first renewal gives a 31 second access token, so the second renewal (after 1 s) ends the session. */
  function endingSession(me: () => Response) {
    let renewals = 0;
    return fakeServer({
      'POST /api/v1/auth/refresh': () =>
        ++renewals === 1
          ? json({ accessToken: 'a1', expiresInSeconds: 31, personId: ME.personId, refreshToken: 'r2' })
          : problem(401, 'UNAUTHORIZED'),
      'GET /api/v1/me': me,
      'POST /api/v1/auth/otp': otp,
      'POST /api/v1/auth/login': () =>
        json({ accessToken: 'a3', expiresInSeconds: 600, personId: ME.personId, refreshToken: 'r3' }),
    });
  }

  it('a session that ends on Profile leads to login and then back to Profile', async () => {
    mockSecure.set('hsp.refreshToken', 'r1');
    global.fetch = endingSession(() => json(ME)).fetch;
    await renderRouter(APP_DIR, { initialUrl: '/profile' });
    expect(await screen.findByTestId('profile-name')).toBeTruthy();
    expect(await screen.findByText('Please log in again.', {}, { timeout: 5000 })).toBeTruthy();
    await logInOnScreen();
    expect(await screen.findByTestId('profile-name')).toBeTruthy();
    expect(screen.queryByTestId('greeting')).toBeNull();
  });

  it('a page asked for at the start without a session opens after login', async () => {
    global.fetch = fakeServer({
      'POST /api/v1/auth/otp': otp,
      'POST /api/v1/auth/login': () =>
        json({ accessToken: 'a3', expiresInSeconds: 600, personId: ME.personId, refreshToken: 'r3' }),
      'GET /api/v1/me': () => json(ME),
    }).fetch;
    await renderRouter(APP_DIR, { initialUrl: '/profile' });
    await logInOnScreen();
    expect(await screen.findByTestId('profile-name')).toBeTruthy();
  });

  const TARGET = '0f8fad5b-d9cb-469f-a165-7086772895aa';
  /** The person is logged out and taps a push whose item belongs to `kind`; then he logs in. */
  async function tapLoggedOut(kind: string, permission: string, routes: Record<string, () => Response>) {
    const ITEM = '0f8fad5b-d9cb-469f-a165-70867728950e';
    const source = { kind, id: TARGET, available: true };
    const item = { id: ITEM, title: 'New notice', body: 'x', createdAt: '2026-12-24T01:00:00Z', read: true, source };
    const server = fakeServer({
      'POST /api/v1/auth/otp': otp,
      'POST /api/v1/auth/login': () =>
        json({ accessToken: 'a3', expiresInSeconds: 600, personId: ME.personId, refreshToken: 'r3' }),
      'GET /api/v1/me': () => json({ ...ME, permissions: ['PROFILE_OWN', 'NOTIFICATIONS_OWN', permission] }),
      [`GET /api/v1/me/inbox-items/${ITEM}`]: () => json(item),
      ...routes,
    });
    global.fetch = server.fetch;
    await renderRouter(APP_DIR, { initialUrl: '/' });
    await screen.findByTestId('mobile-input');
    wantedPage.remember(`/notifications/${ITEM}?open=1`);
    await logInOnScreen();
    return server;
  }

  it('a push of a notice that was tapped while logged out leads to the notice after the login (F-008 AC-9.10)', async () => {
    await tapLoggedOut('NOTICE', 'NOTICES_VIEW', {
      [`GET /api/v1/notices/${TARGET}`]: () =>
        json({
          id: TARGET,
          title: 'Water',
          category: 'NEWS',
          text: 'x',
          publishedAt: '2026-12-24T01:00:00Z',
          files: [],
        }),
    });
    expect((await screen.findByTestId('notice-title')).props.children).toBe('Water');
  });

  it('a push of a complaint that was tapped while logged out leads to the complaint after the login (F-009 AC-4.8)', async () => {
    const own = `GET /api/v1/my-complaints/${TARGET}`;
    const server = await tapLoggedOut('COMPLAINT', 'COMPLAINTS_OWN', { [own]: () => json(mine({ id: TARGET })) });
    expect((await screen.findByTestId('complaint-title')).props.children).toBe('Water leaking in the kitchen');
    expect(server.count(own)).toBe(1);
  });

  it.each([
    ['/my-complaints', 'COMPLAINTS_OWN', 'My complaints'],
    ['/complaints', 'COMPLAINTS_MANAGE', 'All complaints'],
  ])(
    'the menu entry %s opens a working screen, and only with its permission (F-009 AC-6.8)',
    async (url, permission, title) => {
      const list = () => json({ items: [], page: 0, size: 20, totalItems: 0 });
      const server = await openAs(url, [permission], {
        'GET /api/v1/my-complaints': list,
        'GET /api/v1/complaints': list,
      });
      expect((await screen.findByTestId('list-title')).props.children).toBe(title);
      expect(server.count(`GET /api/v1${url}`)).toBeGreaterThan(0);
    },
  );

  it.each(['/my-complaints', '/my-complaints/new', '/complaints', `/complaints/${TARGET}`])(
    'without a permission for complaints %s shows and asks nothing (F-009 AC-6.8)',
    async (url) => {
      const server = await openAs(url, ['PROFILE_OWN'], {});
      expect(await screen.findByTestId('forbidden')).toBeTruthy();
      expect(server.calls.map((c) => c.key).filter((k) => k.includes('complaints'))).toEqual([]);
    },
  );

  /** Opens an address with a running session of a person with these permissions. */
  function openAs(url: string, permissions: string[], routes: Record<string, () => Response>) {
    mockSecure.set('hsp.refreshToken', 'r1');
    return open({ ...renewOk, 'GET /api/v1/me': () => json({ ...ME, permissions }), ...routes }, url);
  }

  it('after a normal logout the person lands on the home screen, not on the page left', async () => {
    mockSecure.set('hsp.refreshToken', 'r1');
    const server = fakeServer({
      'POST /api/v1/auth/refresh': () =>
        json({ accessToken: 'a1', expiresInSeconds: 600, personId: ME.personId, refreshToken: 'r2' }),
      'GET /api/v1/me': () => json(ME),
      'POST /api/v1/auth/logout': () => new Response(null, { status: 204 }),
      'POST /api/v1/auth/otp': otp,
      'POST /api/v1/auth/login': () =>
        json({ accessToken: 'a3', expiresInSeconds: 600, personId: ME.personId, refreshToken: 'r3' }),
    });
    global.fetch = server.fetch;
    await renderRouter(APP_DIR, { initialUrl: '/profile' });
    await act(async () => fireEvent.press(await screen.findByTestId('logout')));
    await logInOnScreen();
    expect(await screen.findByTestId('greeting')).toBeTruthy();
    expect(screen.queryByTestId('profile-name')).toBeNull();
  });

  it('an invited person sees the welcome step first and then the wanted page', async () => {
    mockSecure.set('hsp.refreshToken', 'r1');
    let invited = false;
    // wraps the ending-session server: login makes the person invited, the welcome step activates
    const inner = endingSession(() => json({ ...ME, status: invited ? 'INVITED' : 'ACTIVE' }));
    const wrapped = fakeServer({
      'POST /api/v1/auth/refresh': async (r) => inner.fetch(r),
      'GET /api/v1/me': async (r) => inner.fetch(r),
      'POST /api/v1/auth/otp': async (r) => inner.fetch(r),
      'POST /api/v1/auth/login': async (r) => {
        invited = true;
        return inner.fetch(r);
      },
      'POST /api/v1/me/activation': () => {
        invited = false;
        return json({ ...ME, status: 'ACTIVE' });
      },
    });
    global.fetch = wrapped.fetch;
    await renderRouter(APP_DIR, { initialUrl: '/profile' });
    expect(await screen.findByTestId('profile-name')).toBeTruthy();
    expect(await screen.findByText('Please log in again.', {}, { timeout: 5000 })).toBeTruthy();
    await logInOnScreen();
    expect(await screen.findByTestId('privacy-note')).toBeTruthy();
    expect(screen.queryByTestId('profile-name')).toBeNull();
    await act(async () => fireEvent.press(screen.getByTestId('continue')));
    expect(await screen.findByTestId('profile-name')).toBeTruthy();
  });

  it('the wanted page is kept in memory only and never outside the own pages', async () => {
    wantedPage.remember('/..//evil.example');
    expect(wantedPage.take()).toBeNull();
    wantedPage.remember('/profile');
    expect(wantedPage.take()).toBe('/profile');
    expect(wantedPage.take()).toBeNull();
  });
});
