import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp, router, tokens } from '@/test/renderApp';
import { LoginScreen } from './LoginScreen';

const OTP = 'POST /api/v1/auth/otp';
const LOGIN = 'POST /api/v1/auth/login';
const CODE_REQUEST_ID = '11111111-1111-4111-8111-111111111111';
const otpOk = () =>
  json(
    { codeRequestId: CODE_REQUEST_ID, maskedMobile: '+91 ******3210', expiresInSeconds: 600, resendAfterSeconds: 60 },
    202,
  );

async function toCodeScreen(server: ReturnType<typeof fakeServer>) {
  const user = userEvent.setup();
  renderApp(<LoginScreen />, { fetch: server.fetch, signedIn: false });
  await user.type(await screen.findByLabelText('Mobile number'), '+91 98765 43210');
  await user.click(screen.getByRole('button', { name: 'Send code' }));
  await screen.findByTestId('code-sent-to');
  return user;
}

describe('login screen, number step (AC-1.1, 1.3, 1.8)', () => {
  it('a number that is not valid shows an error on the field and sends nothing (AC-1.3)', async () => {
    const server = fakeServer({ [OTP]: otpOk });
    const user = userEvent.setup();
    renderApp(<LoginScreen />, { fetch: server.fetch, signedIn: false });
    await user.type(await screen.findByLabelText('Mobile number'), '12345');
    await user.click(screen.getByRole('button', { name: 'Send code' }));
    expect(await screen.findByText(/Enter a valid Indian mobile number/)).toBeInTheDocument();
    expect(server.count(OTP)).toBe(0);
  });

  it('sends the number in one notation and shows the masked number and a disabled "Send again" (AC-1.1, 1.7)', async () => {
    const server = fakeServer({ [OTP]: otpOk });
    await toCodeScreen(server);
    expect(server.calls.find((c) => c.key === OTP)?.body).toEqual({ mobile: '+919876543210' });
    expect(screen.getByTestId('code-sent-to').textContent).toBe(
      'If this number is registered, we sent a code to the e-mail address registered for it',
    );
    expect(screen.getByTestId('code-number').textContent).toBe('Mobile number: +91 ******3210');
    expect(screen.getByTestId('code-valid-for').textContent).toBe('Valid for 10 minutes');
    expect(document.body.textContent).not.toContain('@'); // no part of any address (F-025 AC-4.2)
    expect(screen.getByLabelText('Code')).toHaveAttribute('inputmode', 'numeric'); // AC-15.5
    expect(screen.getByRole('button', { name: /Send again in 1:00|Send again in 0:5\d/ })).toBeDisabled();
  });

  it('both steps show the same fixed hint about the mail (F-025 AC-4.6)', async () => {
    const user = userEvent.setup();
    renderApp(<LoginScreen />, { fetch: fakeServer({ [OTP]: otpOk }).fetch, signedIn: false });
    const hint =
      "No mail? Look in the spam folder. Still nothing? Ask your society's committee to check your e-mail address.";
    expect((await screen.findByTestId('mail-hint')).textContent).toBe(hint);
    await user.type(await screen.findByLabelText('Mobile number'), '9876543210');
    await user.click(screen.getByRole('button', { name: 'Send code' }));
    await screen.findByTestId('code-sent-to');
    expect(screen.getByTestId('mail-hint').textContent).toBe(hint);
  });

  it('the code screen always shows the hint about several codes (SEC-12)', async () => {
    await toCodeScreen(fakeServer({ [OTP]: otpOk }));
    expect(screen.getByTestId('several-codes-hint')).toHaveTextContent(
      'Got more than one code? Use the one you asked for on this screen.',
    );
  });

  it('shows how long to wait when a limit is reached (AC-1.8)', async () => {
    const server = fakeServer({ [OTP]: () => problem(429, 'RATE_LIMITED', { retryAfterSeconds: 42 }) });
    const user = userEvent.setup();
    renderApp(<LoginScreen />, { fetch: server.fetch, signedIn: false });
    await user.type(await screen.findByLabelText('Mobile number'), '9876543210');
    await user.click(screen.getByRole('button', { name: 'Send code' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Please wait 45 seconds');
  });

  it('says "Please log in again" when the session of this device ended (AC-2.3)', async () => {
    renderApp(<LoginScreen />, { fetch: fakeServer({}).fetch, signedIn: false, hadSession: true });
    expect(await screen.findByText('Please log in again.')).toBeInTheDocument();
  });

  it('does not say it for a device that never had a session', async () => {
    renderApp(<LoginScreen />, { fetch: fakeServer({}).fetch, signedIn: false });
    await screen.findByLabelText('Mobile number');
    expect(screen.queryByText('Please log in again.')).not.toBeInTheDocument();
  });
});

describe('login screen, code step (AC-1.2, 1.5, 1.6)', () => {
  it('a wrong code shows the tries left and clears the field (AC-1.5)', async () => {
    const server = fakeServer({ [OTP]: otpOk, [LOGIN]: () => problem(400, 'OTP_INCORRECT', { triesLeft: 4 }) });
    const user = await toCodeScreen(server);
    await user.type(screen.getByLabelText('Code'), '123456');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByText('Wrong code. Tries left: 4.')).toBeInTheDocument();
    expect(screen.getByLabelText('Code')).toHaveValue('');
  });

  it('too many wrong codes from the connection say how long to wait and what to do (AC-1.8, BR-6)', async () => {
    const server = fakeServer({
      [OTP]: otpOk,
      [LOGIN]: () => problem(429, 'TOO_MANY_WRONG_CODES', { retryAfterSeconds: 2999 }),
    });
    const user = await toCodeScreen(server);
    await user.type(screen.getByLabelText('Code'), '123456');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Please try again in 50 minutes, or use another connection, for example mobile data instead of Wi-Fi.',
    );
  });

  it('a code that cannot be used says to ask for a new one (AC-1.6)', async () => {
    const server = fakeServer({ [OTP]: otpOk, [LOGIN]: () => problem(400, 'OTP_NOT_VALID') });
    const user = await toCodeScreen(server);
    await user.type(screen.getByLabelText('Code'), '123456');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByText('This code cannot be used. Please ask for a new code.')).toBeInTheDocument();
  });

  it('takes only digits, at most six, and refuses fewer than six without calling the server', async () => {
    const server = fakeServer({ [OTP]: otpOk, [LOGIN]: () => json(tokens) });
    const user = await toCodeScreen(server);
    await user.type(screen.getByLabelText('Code'), '12a3-45');
    expect(screen.getByLabelText('Code')).toHaveValue('12345');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByText('Enter the 6 digits of the code')).toBeInTheDocument();
    expect(server.count(LOGIN)).toBe(0);
  });

  it('the right code logs in and goes to the page that was wanted (AC-1.2, 2.3)', async () => {
    window.history.pushState({}, '', '/login?next=%2Fprofile');
    const server = fakeServer({ [OTP]: otpOk, [LOGIN]: () => json(tokens), 'GET /api/v1/me': () => json(ME) });
    const user = await toCodeScreen(server);
    await user.type(screen.getByLabelText('Code'), '123456');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    await waitFor(() => expect(router.replace).toHaveBeenCalledWith('/profile'));
    expect(server.calls.find((c) => c.key === LOGIN)?.body).toEqual({
      codeRequestId: CODE_REQUEST_ID,
      mobile: '+919876543210',
      code: '123456',
      client: 'WEB',
    });
    window.history.pushState({}, '', '/');
  });

  it('"Change number" goes back to the number step', async () => {
    const server = fakeServer({ [OTP]: otpOk });
    const user = await toCodeScreen(server);
    await user.click(screen.getByRole('button', { name: 'Change number' }));
    expect(await screen.findByLabelText('Mobile number')).toBeInTheDocument();
  });
});

describe('login screen, other states', () => {
  it('an already signed in person goes straight on (E-9)', async () => {
    renderApp(<LoginScreen />, { fetch: fakeServer({}).fetch, signedIn: true });
    await waitFor(() => expect(router.replace).toHaveBeenCalledWith('/'));
  });
});
