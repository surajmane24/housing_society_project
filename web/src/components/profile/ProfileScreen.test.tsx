import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { ProfileScreen } from './ProfileScreen';

const replace = vi.fn();
const original = window.location;
beforeEach(() => {
  replace.mockClear();
  Object.defineProperty(window, 'location', { value: { ...original, replace }, writable: true, configurable: true });
});
afterEach(() => Object.defineProperty(window, 'location', { value: original, writable: true, configurable: true }));

const me = { 'GET /api/v1/me': () => json({ ...ME, email: 'asha@example.test', flatLabels: ['A-302'] }) };

describe('profile screen (AC-7.1, 2.4, 2.5)', () => {
  it('shows the own data', async () => {
    renderApp(<ProfileScreen />, { fetch: fakeServer(me).fetch });
    expect(await screen.findByTestId('profile-name')).toHaveTextContent('Asha Patil');
    expect(screen.getByTestId('profile-mobile')).toHaveTextContent('+919000000101');
    expect(screen.getByText('asha@example.test')).toBeInTheDocument();
    expect(screen.getByText('A-302')).toBeInTheDocument();
    expect(screen.getByText('Society Admin')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'System status' })).toHaveAttribute('href', '/status');
  });

  it('logs out through the API, ends the session on the device and opens the login page', async () => {
    const server = fakeServer({ ...me, 'POST /api/v1/auth/logout': () => new Response(null, { status: 204 }) });
    const { session } = renderApp(<ProfileScreen />, { fetch: server.fetch, start: true });
    await userEvent.setup().click(await screen.findByRole('button', { name: 'Log out' }));
    await waitFor(() => expect(replace).toHaveBeenCalledWith('/login'));
    expect(server.count('POST /api/v1/auth/logout')).toBe(1);
    expect(session.getState()).toEqual({ status: 'signedOut', reason: 'loggedOut' });
    expect(session.getAccessToken()).toBeNull();
  });

  it('when the server cannot be reached the person stays signed in and is told so (design 6.2)', async () => {
    const base = fakeServer(me);
    const fetch = (async (request: Request) => {
      if (request.url.endsWith('/auth/logout')) throw new TypeError('Failed to fetch');
      return base.fetch(request);
    }) as typeof globalThis.fetch;
    const { session } = renderApp(<ProfileScreen />, { fetch, start: true });
    await userEvent.setup().click(await screen.findByRole('button', { name: 'Log out' }));
    expect(await screen.findByText(/Could not log out because the server cannot be reached/)).toBeInTheDocument();
    expect(session.getState().status).toBe('signedIn');
    expect(replace).not.toHaveBeenCalled();
  });

  it('"Log out of all devices" asks first and then ends every session (AC-2.5)', async () => {
    const server = fakeServer({ ...me, 'POST /api/v1/auth/logout-all': () => new Response(null, { status: 204 }) });
    const user = userEvent.setup();
    renderApp(<ProfileScreen />, { fetch: server.fetch });
    await user.click(await screen.findByRole('button', { name: 'Log out of all devices' }));
    expect(await screen.findByRole('alertdialog')).toHaveTextContent('Every session of yours ends');
    expect(server.count('POST /api/v1/auth/logout-all')).toBe(0);
    await user.click(screen.getByRole('alertdialog').querySelector('button:last-of-type') as HTMLElement);
    await waitFor(() => expect(replace).toHaveBeenCalledWith('/login'));
    expect(server.count('POST /api/v1/auth/logout-all')).toBe(1);
  });

  it('cancelling the question changes nothing', async () => {
    const server = fakeServer({ ...me, 'POST /api/v1/auth/logout-all': () => new Response(null, { status: 204 }) });
    const user = userEvent.setup();
    renderApp(<ProfileScreen />, { fetch: server.fetch });
    await user.click(await screen.findByRole('button', { name: 'Log out of all devices' }));
    await user.click(await screen.findByRole('button', { name: 'Cancel' }));
    expect(server.count('POST /api/v1/auth/logout-all')).toBe(0);
    expect(replace).not.toHaveBeenCalled();
  });

  describe('edit (AC-7.2, 7.4, 7.5)', () => {
    it('saves name, email and language with the version, and shows the new values', async () => {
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
      const user = userEvent.setup();
      renderApp(<ProfileScreen />, { fetch: server.fetch });
      await user.click(await screen.findByRole('button', { name: 'Edit profile' }));
      const name = screen.getByLabelText('Name');
      await user.clear(name);
      await user.type(name, 'Asha P');
      const email = screen.getByLabelText('Email');
      await user.clear(email);
      await user.type(email, 'a@b.in');
      await user.click(screen.getByRole('button', { name: 'Save' }));
      await waitFor(() => expect(screen.getByTestId('profile-name')).toHaveTextContent('Asha P'));
      expect(server.calls.find((c) => c.key === 'PUT /api/v1/me')!.body).toEqual({
        name: 'Asha P',
        email: 'a@b.in',
        language: 'en',
        version: 3,
      });
      expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument();
    });

    it('shows an error on the field and sends nothing for an empty name or a bad email', async () => {
      const server = fakeServer({ ...me, 'PUT /api/v1/me': () => json(ME) });
      const user = userEvent.setup();
      renderApp(<ProfileScreen />, { fetch: server.fetch });
      await user.click(await screen.findByRole('button', { name: 'Edit profile' }));
      await user.clear(screen.getByLabelText('Name'));
      await user.clear(screen.getByLabelText('Email'));
      await user.type(screen.getByLabelText('Email'), 'nope');
      await user.click(screen.getByRole('button', { name: 'Save' }));
      expect(await screen.findByText('This field is required')).toBeInTheDocument();
      expect(screen.getByText('Enter a valid email address')).toBeInTheDocument();
      expect(server.count('PUT /api/v1/me')).toBe(0);
    });

    it('has no field for the number, roles or flat (AC-7.4) and shows the hint', async () => {
      renderApp(<ProfileScreen />, { fetch: fakeServer(me).fetch });
      await userEvent.setup().click(await screen.findByRole('button', { name: 'Edit profile' }));
      expect(screen.queryByLabelText('Mobile number')).not.toBeInTheDocument();
      expect(screen.queryByLabelText('Flat')).not.toBeInTheDocument();
      expect(screen.getByText('To change your mobile number, ask a Society Admin.')).toBeInTheDocument();
    });
  });
});
