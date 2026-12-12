import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, nav, renderApp, router } from '@/test/renderApp';
import { RequireSession } from './RequireSession';

const page = <RequireSession>secret page</RequireSession>;
const me = (patch: object = {}) => ({ 'GET /api/v1/me': () => json({ ...ME, ...patch }) });

describe('RequireSession (AC-2.7, 2.3, 5.6, 7.3)', () => {
  it('without a session the page is not shown, and the login opens with the wanted page in ?next', async () => {
    nav.pathname = '/profile';
    renderApp(page, { fetch: fakeServer({}).fetch, signedIn: false });
    await waitFor(() => expect(router.replace).toHaveBeenCalledWith('/login?next=%2Fprofile'));
    expect(screen.queryByText('secret page')).not.toBeInTheDocument();
  });

  it('shows the page for a signed in, active person', async () => {
    renderApp(page, { fetch: fakeServer(me()).fetch });
    expect(await screen.findByText('secret page')).toBeInTheDocument();
    expect(router.replace).not.toHaveBeenCalled();
  });

  it('an invited person is sent to the welcome step from every other page', async () => {
    nav.pathname = '/profile';
    renderApp(page, { fetch: fakeServer(me({ status: 'INVITED' })).fetch });
    await waitFor(() => expect(router.replace).toHaveBeenCalledWith('/welcome'));
    expect(screen.queryByText('secret page')).not.toBeInTheDocument();
  });

  it('an active person on the welcome page is sent home', async () => {
    nav.pathname = '/welcome';
    renderApp(page, { fetch: fakeServer(me()).fetch });
    await waitFor(() => expect(router.replace).toHaveBeenCalledWith('/'));
  });

  it('when the server cannot be reached the person is not logged out and can try again (E-2)', async () => {
    let up = false;
    const server = fakeServer({
      ...me(),
      'POST /api/v1/auth/refresh': () => json({}),
    });
    const flaky = (async (request: Request) => {
      if (!up) throw new TypeError('Failed to fetch');
      return server.fetch(request);
    }) as typeof globalThis.fetch;
    const { session } = renderApp(page, { fetch: flaky, signedIn: true });
    // the session itself signs in through its own renewal; here the profile call fails instead
    expect(await screen.findByText(/cannot be reached/, {}, { timeout: 6000 })).toBeInTheDocument();
    expect(session.getState().status).toBe('signedIn');
    up = true;
    await userEvent.setup().click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByText('secret page')).toBeInTheDocument();
  });

  it('the language of the profile wins after login (AC-7.3)', async () => {
    window.localStorage.removeItem('hsp.lang');
    renderApp(page, { fetch: fakeServer(me({ language: 'hi' })).fetch });
    await screen.findByText('secret page');
    await waitFor(() => expect(window.localStorage.getItem('hsp.lang')).toBe('hi'));
  });
});
