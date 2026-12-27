import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { ProfileScreen } from './ProfileScreen';

const withEmail = (confirmed: boolean) => ({
  'GET /api/v1/me': () => json({ ...ME, email: 'asha@example.test', emailConfirmed: confirmed }),
});
const sent = { 'POST /api/v1/me/email-confirmation': () => json({ validUntil: '2026-12-21T10:15:00Z' }, 202) };

describe('e-mail confirmation in the profile (AC-6.1, 6.3, 6.4)', () => {
  it('shows "Not confirmed" and "Send code" for an address that is not confirmed (AC-6.1)', async () => {
    renderApp(<ProfileScreen />, { fetch: fakeServer(withEmail(false)).fetch });
    expect(await screen.findByTestId('email-confirm-status')).toHaveTextContent('Not confirmed');
    expect(screen.getByRole('button', { name: 'Send code' })).toBeEnabled();
    expect(screen.queryByLabelText('6-digit code')).not.toBeInTheDocument();
  });

  it('shows "Confirmed" and no button for a confirmed address, and nothing without an address', async () => {
    const { unmount } = renderApp(<ProfileScreen />, { fetch: fakeServer(withEmail(true)).fetch });
    expect(await screen.findByTestId('email-confirm-status')).toHaveTextContent('Confirmed');
    expect(screen.queryByRole('button', { name: 'Send code' })).not.toBeInTheDocument();
    unmount();
    renderApp(<ProfileScreen />, {
      fetch: fakeServer({ 'GET /api/v1/me': () => json({ ...ME, email: undefined }) }).fetch,
    });
    await screen.findByTestId('profile-name');
    expect(screen.queryByTestId('email-confirm-status')).not.toBeInTheDocument();
  });

  it('"Send code" asks for a code, then the 6 digits confirm the address (AC-6.3)', async () => {
    let confirmed = false;
    const server = fakeServer({
      'GET /api/v1/me': () => json({ ...ME, email: 'asha@example.test', emailConfirmed: confirmed }),
      ...sent,
      'POST /api/v1/me/email-confirmation/verify': () => {
        confirmed = true;
        return json({ emailConfirmed: true });
      },
    });
    const user = userEvent.setup();
    renderApp(<ProfileScreen />, { fetch: server.fetch });
    await user.click(await screen.findByRole('button', { name: 'Send code' }));
    expect(await screen.findByText(/6-digit code to your e-mail address/)).toBeInTheDocument();
    await user.type(screen.getByLabelText('6-digit code'), '123456');
    await user.click(screen.getByRole('button', { name: 'Confirm' }));
    await waitFor(() => expect(screen.getByTestId('email-confirm-status')).toHaveTextContent('Confirmed'));
    expect(server.calls.find((c) => c.key === 'POST /api/v1/me/email-confirmation/verify')?.body).toEqual({
      code: '123456',
    });
  });

  it('a wrong code shows "This code is not right" with the tries left and clears the field (AC-6.3)', async () => {
    const server = fakeServer({
      ...withEmail(false),
      ...sent,
      'POST /api/v1/me/email-confirmation/verify': () => problem(400, 'EMAIL_CODE_WRONG', { triesLeft: 4 }),
    });
    const user = userEvent.setup();
    renderApp(<ProfileScreen />, { fetch: server.fetch });
    await user.click(await screen.findByRole('button', { name: 'Send code' }));
    await user.type(await screen.findByLabelText('6-digit code'), '000000');
    await user.click(screen.getByRole('button', { name: 'Confirm' }));
    // the profile also holds other sections with their own alerts (slice D); only this section counts
    expect(await within(await screen.findByTestId('email-confirm')).findByRole('alert')).toHaveTextContent(
      'This code is not right. 4 tries left.',
    );
    expect(screen.getByLabelText('6-digit code')).toHaveValue('');
    expect(screen.getByTestId('email-confirm-status')).toHaveTextContent('Not confirmed');
  });

  it('only six digits are sent: other text is refused on the field, nothing goes to the server', async () => {
    const server = fakeServer({ ...withEmail(false), ...sent });
    const user = userEvent.setup();
    renderApp(<ProfileScreen />, { fetch: server.fetch });
    await user.click(await screen.findByRole('button', { name: 'Send code' }));
    await user.type(await screen.findByLabelText('6-digit code'), '12ab');
    await user.click(screen.getByRole('button', { name: 'Confirm' }));
    expect(await screen.findByText('Enter the 6 digits of the code')).toBeInTheDocument();
    expect(server.count('POST /api/v1/me/email-confirmation/verify')).toBe(0);
  });

  it('a 4th code in an hour shows "Please wait" and the time, and the button waits (AC-6.4)', async () => {
    const server = fakeServer({
      ...withEmail(false),
      'POST /api/v1/me/email-confirmation': () => problem(429, 'RATE_LIMITED', { retryAfterSeconds: 754 }),
    });
    const user = userEvent.setup();
    renderApp(<ProfileScreen />, { fetch: server.fetch });
    await user.click(await screen.findByRole('button', { name: 'Send code' }));
    const button = await screen.findByRole('button', { name: /Please wait 12:3\d/ });
    expect(button).toBeDisabled();
  });

  it('a missing address or a confirmed one on the server shows the error text', async () => {
    const server = fakeServer({
      ...withEmail(false),
      'POST /api/v1/me/email-confirmation': () => problem(409, 'EMAIL_MISSING'),
    });
    const user = userEvent.setup();
    renderApp(<ProfileScreen />, { fetch: server.fetch });
    await user.click(await screen.findByRole('button', { name: 'Send code' }));
    // the profile also holds other sections with their own alerts (slice D); only this section counts
    expect(await within(await screen.findByTestId('email-confirm')).findByRole('alert')).toHaveTextContent(
      'Add an e-mail address to your profile first.',
    );
  });
});
