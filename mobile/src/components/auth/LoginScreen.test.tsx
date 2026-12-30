import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { fakeServer, json, problem, tokens, ME } from '@/test/server';
import { renderApp } from '@/test/renderApp';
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
  const app = await renderApp(<LoginScreen />, { fetch: server.fetch, start: true });
  await act(async () => fireEvent.changeText(screen.getByTestId('mobile-input'), '+91 98765 43210'));
  await act(async () => fireEvent.press(screen.getByTestId('send-code')));
  await screen.findByTestId('code-sent-to');
  return app;
}

describe('login screen, number step (AC-1.1, 1.3, 1.8)', () => {
  it('a number that is not valid shows an error on the field and sends nothing (AC-1.3)', async () => {
    const server = fakeServer({ [OTP]: otpOk });
    await renderApp(<LoginScreen />, { fetch: server.fetch, start: true });
    await act(async () => fireEvent.changeText(screen.getByTestId('mobile-input'), '12345'));
    await act(async () => fireEvent.press(screen.getByTestId('send-code')));
    expect(await screen.findByText(/Enter a valid Indian mobile number/)).toBeTruthy();
    expect(server.count(OTP)).toBe(0);
  });

  it('sends the number in one notation, shows the masked number and a disabled "Send again" (AC-1.1, 1.7)', async () => {
    const server = fakeServer({ [OTP]: otpOk });
    await toCodeScreen(server);
    expect(server.calls.find((c) => c.key === OTP)?.body).toEqual({ mobile: '+919876543210' });
    expect(screen.getByTestId('code-sent-to').props.children).toBe(
      'If this number is registered, we sent a code to the e-mail address registered for it',
    );
    expect(screen.getByTestId('code-number').props.children).toBe('Mobile number: +91 ******3210');
    expect(screen.getByTestId('code-valid-for').props.children).toBe('Valid for 10 minutes');
    expect(screen.queryByText(/@/)).toBeNull(); // no part of any address (F-025 AC-4.2)
    expect(screen.getByTestId('send-again').props.accessibilityState.disabled).toBe(true);
    expect(screen.getByTestId('send-again').props.accessibilityLabel).toMatch(/Send again in (1:00|0:5\d)/);
  });

  it('too many wrong codes from the connection say how long to wait (AC-1.8, BR-6)', async () => {
    const server = fakeServer({
      [OTP]: otpOk,
      [LOGIN]: () => problem(429, 'TOO_MANY_WRONG_CODES', { retryAfterSeconds: 2999 }),
    });
    await toCodeScreen(server);
    await act(async () => fireEvent.changeText(screen.getByTestId('code-input'), '123456'));
    await act(async () => fireEvent.press(screen.getByTestId('submit-code')));
    expect(await screen.findByText(/Please try again in 50 minutes, or use another connection/)).toBeTruthy();
  });

  it('both steps show the same fixed hint about the mail (F-025 AC-4.6)', async () => {
    const hint =
      "No mail? Look in the spam folder. Still nothing? Ask your society's committee to check your e-mail address.";
    const server = fakeServer({ [OTP]: otpOk });
    await renderApp(<LoginScreen />, { fetch: server.fetch, start: true });
    expect((await screen.findByTestId('mail-hint')).props.children).toBe(hint);
    await act(async () => fireEvent.changeText(screen.getByTestId('mobile-input'), '9876543210'));
    await act(async () => fireEvent.press(screen.getByTestId('send-code')));
    await screen.findByTestId('code-sent-to');
    expect(screen.getByTestId('mail-hint').props.children).toBe(hint);
  });

  it('the code screen always shows the hint about several codes (SEC-12)', async () => {
    await toCodeScreen(fakeServer({ [OTP]: otpOk }));
    expect(screen.getByTestId('several-codes-hint').props.children).toBe(
      'Got more than one code? Use the one you asked for on this screen.',
    );
  });

  it('the code field asks for the number pad and the one-time-code autofill (DC-3, prepared)', async () => {
    await toCodeScreen(fakeServer({ [OTP]: otpOk }));
    const field = screen.getByTestId('code-input');
    expect(field.props.keyboardType).toBe('number-pad');
    expect(field.props.textContentType).toBe('oneTimeCode');
    expect(field.props.autoComplete).toBe('one-time-code');
    expect(field.props.maxLength).toBe(6);
  });

  it('shows how long to wait when a limit is reached (AC-1.8)', async () => {
    const server = fakeServer({ [OTP]: () => problem(429, 'RATE_LIMITED', { retryAfterSeconds: 42 }) });
    await renderApp(<LoginScreen />, { fetch: server.fetch, start: true });
    await act(async () => fireEvent.changeText(screen.getByTestId('mobile-input'), '9876543210'));
    await act(async () => fireEvent.press(screen.getByTestId('send-code')));
    expect(await screen.findByText('Please wait 45 seconds before you ask for a new code.')).toBeTruthy();
  });

  it('says "Please log in again" when the stored session was refused (AC-2.3)', async () => {
    const server = fakeServer({ 'POST /api/v1/auth/refresh': () => problem(401, 'UNAUTHORIZED') });
    await renderApp(<LoginScreen />, { fetch: server.fetch, refreshToken: 'old-token', start: true });
    expect(await screen.findByText('Please log in again.')).toBeTruthy();
  });

  it('does not say it for a phone that never had a session', async () => {
    await renderApp(<LoginScreen />, { fetch: fakeServer({}).fetch, start: true });
    await screen.findByTestId('mobile-input');
    expect(screen.queryByText('Please log in again.')).toBeNull();
  });
});

describe('login screen, code step (AC-1.2, 1.5, 1.6)', () => {
  it('a wrong code shows the tries left and clears the field (AC-1.5)', async () => {
    const server = fakeServer({ [OTP]: otpOk, [LOGIN]: () => problem(400, 'OTP_INCORRECT', { triesLeft: 4 }) });
    await toCodeScreen(server);
    await act(async () => fireEvent.changeText(screen.getByTestId('code-input'), '123456'));
    await act(async () => fireEvent.press(screen.getByTestId('submit-code')));
    expect(await screen.findByText('Wrong code. Tries left: 4.')).toBeTruthy();
    expect(screen.getByTestId('code-input').props.value).toBe('');
  });

  it('keeps only digits, at most six, and refuses fewer than six without calling the server', async () => {
    const server = fakeServer({ [OTP]: otpOk, [LOGIN]: () => json(tokens) });
    await toCodeScreen(server);
    await act(async () => fireEvent.changeText(screen.getByTestId('code-input'), '12a3-45'));
    expect(screen.getByTestId('code-input').props.value).toBe('12345');
    await act(async () => fireEvent.press(screen.getByTestId('submit-code')));
    expect(await screen.findByText('Enter the 6 digits of the code')).toBeTruthy();
    expect(server.count(LOGIN)).toBe(0);
  });

  it('the right code logs in as a MOBILE client and the renewal token goes to the protected store (AC-1.2, 2.8)', async () => {
    const server = fakeServer({ [OTP]: otpOk, [LOGIN]: () => json(tokens), 'GET /api/v1/me': () => json(ME) });
    const { session, store } = await toCodeScreen(server);
    await act(async () => fireEvent.changeText(screen.getByTestId('code-input'), '123456'));
    await act(async () => fireEvent.press(screen.getByTestId('submit-code')));
    await waitFor(() => expect(session.getState().status).toBe('signedIn'));
    expect(server.calls.find((c) => c.key === LOGIN)?.body).toEqual({
      codeRequestId: CODE_REQUEST_ID,
      mobile: '+919876543210',
      code: '123456',
      client: 'MOBILE',
    });
    expect(store.value()).toBe('refresh-1');
  });

  it('"Change number" goes back to the number step', async () => {
    await toCodeScreen(fakeServer({ [OTP]: otpOk }));
    await act(async () => fireEvent.press(screen.getByTestId('change-number')));
    expect(await screen.findByTestId('mobile-input')).toBeTruthy();
  });
});

// Tester, F-002 fix round: the edge values of the waiting-time text on the real mobile screen (design 14.8 FR-8)
describe('waiting-time text at the edges, mobile (tester)', () => {
  it.each([
    [59, 'Please wait 60 seconds before you ask for a new code.'],
    [60, 'Please wait 60 seconds before you ask for a new code.'],
    [90, 'Please wait 90 seconds before you ask for a new code.'],
    [91, 'Please wait 2 minutes before you ask for a new code.'],
    [89 * 60, 'Please wait 89 minutes before you ask for a new code.'],
    [90 * 60, 'Please wait 90 minutes before you ask for a new code.'],
    [91 * 60, 'Please wait about 2 hours before you ask for a new code.'],
    [81419, 'Please wait about 23 hours before you ask for a new code.'],
  ])('%s s on the number screen reads "%s"', async (seconds, text) => {
    const server = fakeServer({ [OTP]: () => problem(429, 'RATE_LIMITED', { retryAfterSeconds: seconds }) });
    await renderApp(<LoginScreen />, { fetch: server.fetch, start: true });
    await act(async () => fireEvent.changeText(screen.getByTestId('mobile-input'), '9876543210'));
    await act(async () => fireEvent.press(screen.getByTestId('send-code')));
    expect(await screen.findByText(text)).toBeTruthy();
  });

  it('too many wrong codes with 81419 s says "about 23 hours" and the mobile-data hint', async () => {
    const server = fakeServer({
      [OTP]: otpOk,
      [LOGIN]: () => problem(429, 'TOO_MANY_WRONG_CODES', { retryAfterSeconds: 81419 }),
    });
    await toCodeScreen(server);
    await act(async () => fireEvent.changeText(screen.getByTestId('code-input'), '123456'));
    await act(async () => fireEvent.press(screen.getByTestId('submit-code')));
    expect(await screen.findByText(/try again in about 23 hours, or use another connection.*mobile data/)).toBeTruthy();
  });
});
