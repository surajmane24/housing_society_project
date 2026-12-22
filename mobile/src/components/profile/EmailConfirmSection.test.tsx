import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { fakeServer, json, ME, problem } from '@/test/server';
import { renderApp } from '@/test/renderApp';
import { ProfileScreen } from './ProfileScreen';

jest.mock('expo-router', () => ({ useRouter: () => ({ push: jest.fn() }) }));

const withEmail = (confirmed: boolean) => ({
  'GET /api/v1/me': () => json({ ...ME, email: 'asha@example.test', emailConfirmed: confirmed }),
});
const sent = { 'POST /api/v1/me/email-confirmation': () => json({ validUntil: '2026-12-21T10:15:00Z' }, 202) };

describe('e-mail confirmation in the profile (AC-6.1, 6.3, 6.4)', () => {
  it('shows "Not confirmed" and "Send code" for an address that is not confirmed (AC-6.1)', async () => {
    await renderApp(<ProfileScreen />, { fetch: fakeServer(withEmail(false)).fetch });
    expect((await screen.findByTestId('email-confirm-status')).props.children).toBe('Not confirmed');
    expect(screen.getByText('Send code')).toBeTruthy();
    expect(screen.queryByTestId('email-confirm-code')).toBeNull();
  });

  it('shows "Confirmed" and no button for a confirmed address', async () => {
    await renderApp(<ProfileScreen />, { fetch: fakeServer(withEmail(true)).fetch });
    expect((await screen.findByTestId('email-confirm-status')).props.children).toBe('Confirmed');
    expect(screen.queryByTestId('email-confirm-send')).toBeNull();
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
    await renderApp(<ProfileScreen />, { fetch: server.fetch });
    const send = await screen.findByTestId('email-confirm-send');
    await act(async () => fireEvent.press(send));
    const field = await screen.findByTestId('email-confirm-code');
    await act(async () => fireEvent.changeText(field, '123456'));
    await act(async () => fireEvent.press(screen.getByTestId('email-confirm-submit')));
    await waitFor(() => expect(screen.getByTestId('email-confirm-status').props.children).toBe('Confirmed'));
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
    await renderApp(<ProfileScreen />, { fetch: server.fetch });
    const send = await screen.findByTestId('email-confirm-send');
    await act(async () => fireEvent.press(send));
    const field = await screen.findByTestId('email-confirm-code');
    await act(async () => fireEvent.changeText(field, '000000'));
    await act(async () => fireEvent.press(screen.getByTestId('email-confirm-submit')));
    expect(await screen.findByText('This code is not right. 4 tries left.')).toBeTruthy();
    expect(screen.getByTestId('email-confirm-code').props.value).toBe('');
  });

  it('only six digits are sent: other text is refused on the field, nothing goes to the server', async () => {
    const server = fakeServer({ ...withEmail(false), ...sent });
    await renderApp(<ProfileScreen />, { fetch: server.fetch });
    const send = await screen.findByTestId('email-confirm-send');
    await act(async () => fireEvent.press(send));
    const field = await screen.findByTestId('email-confirm-code');
    await act(async () => fireEvent.changeText(field, '12ab'));
    await act(async () => fireEvent.press(screen.getByTestId('email-confirm-submit')));
    expect(await screen.findByText('Enter the 6 digits of the code')).toBeTruthy();
    expect(server.count('POST /api/v1/me/email-confirmation/verify')).toBe(0);
  });

  it('a 4th code in an hour shows "Please wait" and the time, and the button waits (AC-6.4)', async () => {
    const server = fakeServer({
      ...withEmail(false),
      'POST /api/v1/me/email-confirmation': () => problem(429, 'RATE_LIMITED', { retryAfterSeconds: 754 }),
    });
    await renderApp(<ProfileScreen />, { fetch: server.fetch });
    const send = await screen.findByTestId('email-confirm-send');
    await act(async () => fireEvent.press(send));
    expect(await screen.findByText(/Please wait 12:3\d/)).toBeTruthy();
    expect(screen.getByTestId('email-confirm-send').props.accessibilityState.disabled).toBe(true);
  });
});
