import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { PersonScreen } from '@/components/people/PersonScreen';
import { fakeServer, json, ME, problem } from '@/test/server';
import { renderApp } from '@/test/renderApp';
import { ChangeEmailScreen } from './ChangeEmailScreen';

/** F-025 slice D on the phone: the twin of the web test (US-8, US-9, AC-15.1). */
const mockReplace = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: jest.fn(), replace: mockReplace }) }));

const BASE = '/api/v1/me/login-email/change';
const state =
  (step: string, hasAddress = true) =>
  () =>
    json({ step, hasAddress });
const me = { 'GET /api/v1/me': () => json(ME) };
const press = async (id: string) => act(async () => fireEvent.press(await screen.findByTestId(id)));
const type = async (id: string, value: string) => fireEvent.changeText(await screen.findByTestId(id), value);

describe('S-62: my login address (US-8)', () => {
  it('a code from the old mailbox, then one from the new one; then it says what happened', async () => {
    const server = fakeServer({
      ...me,
      [`GET ${BASE}`]: state('NONE'),
      [`POST ${BASE}`]: state('PROVE_CURRENT'),
      [`POST ${BASE}/current-code`]: state('ENTER_NEW'),
      [`POST ${BASE}/new-address`]: state('PROVE_NEW'),
      [`POST ${BASE}/new-code`]: () => json({ ...ME, email: 'new@example.in' }),
    });
    await renderApp(<ChangeEmailScreen />, { fetch: server.fetch });
    await press('change-email-start');
    expect(
      screen.getByText('Cannot read that mailbox any more? Ask your Society Admin to change the address.'),
    ).toBeTruthy();
    expect(screen.queryByTestId('change-email-new')).toBeNull();
    await type('change-email-current-code', '12');
    await press('change-email-continue');
    expect(server.count(`POST ${BASE}/current-code`)).toBe(0);
    await type('change-email-current-code', '123456');
    await press('change-email-continue');

    expect((await screen.findByTestId('change-email-new')).props.keyboardType).toBe('email-address');
    expect(screen.getByText('Everyone who can read this mailbox can log in as you.')).toBeTruthy();
    expect(screen.getByText('Other devices will be logged out.')).toBeTruthy();
    await type('change-email-new', 'nope');
    await press('change-email-send');
    expect(server.count(`POST ${BASE}/new-address`)).toBe(0);
    await type('change-email-new', 'new@example.in');
    await press('change-email-send');
    await type('change-email-new-code', '654321');
    await press('change-email-finish');
    expect((await screen.findByTestId('change-email-done')).props.children).toBe(
      'Your login codes now go to new@example.in.',
    );
    expect(server.calls.find((c) => c.key === `POST ${BASE}/new-code`)!.body).toEqual({
      email: 'new@example.in',
      code: '654321',
    });
  });

  it('without an address it starts with the new one', async () => {
    await renderApp(<ChangeEmailScreen />, {
      fetch: fakeServer({
        'GET /api/v1/me': () => json({ ...ME, email: undefined }),
        [`GET ${BASE}`]: state('ENTER_NEW', false),
      }).fetch,
    });
    expect(await screen.findByTestId('change-email-new')).toBeTruthy();
    expect(screen.queryByTestId('change-email-step')).toBeNull();
    expect(screen.queryByText('Other devices will be logged out.')).toBeNull();
  });

  it('no place for the code today: it says so and stays where it is (B-091)', async () => {
    await renderApp(<ChangeEmailScreen />, {
      fetch: fakeServer({
        ...me,
        [`GET ${BASE}`]: state('NONE'),
        [`POST ${BASE}`]: () => problem(429, 'RATE_LIMITED', { limit: 'account-mail', retryAfterSeconds: 7200 }),
      }).fetch,
    });
    await press('change-email-start');
    expect(
      await screen.findByText(/^No more codes for an address change can be sent today\. Nothing was changed\./),
    ).toBeTruthy();
    expect(screen.queryByTestId('change-email-current-code')).toBeNull();
  });

  it('no place for the message to the old mailbox: nothing was changed, the change is ended and can be started again (B-113, B-121)', async () => {
    let ended = false;
    const server = fakeServer({
      ...me,
      [`GET ${BASE}`]: () => state(ended ? 'NONE' : 'ENTER_NEW')(),
      [`POST ${BASE}/new-address`]: state('PROVE_NEW'),
      [`POST ${BASE}/new-code`]: () => {
        ended = true;
        return problem(429, 'RATE_LIMITED', { limit: 'account-mail', retryAfterSeconds: 7200 });
      },
    });
    await renderApp(<ChangeEmailScreen />, { fetch: server.fetch });
    await type('change-email-new', 'new@example.in');
    await press('change-email-send');
    await type('change-email-new-code', '654321');
    await press('change-email-finish');
    expect(await screen.findByText(/Nothing was changed\. Please try again in about 2 hours\./)).toBeTruthy();
    expect(screen.queryByTestId('change-email-done')).toBeNull();
    expect(await screen.findByTestId('change-email-start')).toBeTruthy();
    expect(screen.queryByTestId('change-email-new-code')).toBeNull();
    expect(screen.getByText(/Nothing was changed\. Please try again in about 2 hours\./)).toBeTruthy();
  });

  it('Cancel ends the change on the server and goes back to the profile', async () => {
    const server = fakeServer({
      ...me,
      [`GET ${BASE}`]: state('PROVE_CURRENT'),
      [`DELETE ${BASE}`]: () => new Response(null, { status: 204 }),
    });
    await renderApp(<ChangeEmailScreen />, { fetch: server.fetch });
    await press('change-email-cancel');
    await waitFor(() => expect(mockReplace).toHaveBeenCalledWith('/profile'));
    expect(server.count(`DELETE ${BASE}`)).toBe(1);
  });
});

describe('S-7: the address of somebody else (US-9, AC-9.11)', () => {
  const person = {
    id: 'p1',
    name: 'Ravi Kulkarni',
    maskedMobile: '+91 ******0102',
    email: 'old@example.in',
    emailState: 'CONFIRMED',
    flatLabels: [],
    residences: [],
    roles: ['OWNER'],
    status: 'ACTIVE',
    invitedAt: '2026-12-01T05:00:00Z',
    self: false,
    version: 7,
  };
  const PUT = 'PUT /api/v1/people/p1/login-email';
  const server = (permissions: string[], self = false) =>
    fakeServer({
      'GET /api/v1/me': () => json({ ...ME, permissions }),
      'GET /api/v1/people/p1': () => json({ ...person, self }),
      [PUT]: () => problem(409, 'CONCURRENT_MODIFICATION'),
    });

  it('needs the tick, sends the version, and a stale page says so', async () => {
    const s = server(['PEOPLE_VIEW', 'PEOPLE_LOGIN_EMAIL']);
    await renderApp(<PersonScreen id="p1" />, { fetch: s.fetch });
    await press('person-change-email');
    await type('person-new-email', 'new@example.in');
    await press('person-email-save');
    expect(await screen.findByText('Please tick this box first')).toBeTruthy();
    expect(s.count(PUT)).toBe(0);
    await press('person-email-confirm-yes');
    await press('person-email-save');
    await waitFor(() => expect(s.count(PUT)).toBe(1));
    expect(s.calls.find((c) => c.key === PUT)!.body).toEqual({ email: 'new@example.in', version: 7, confirmed: true });
    expect(await screen.findByText(/Someone changed this/)).toBeTruthy();
  });

  it('no place for the message to the old mailbox: the form says that nothing was changed and when to try again (B-113)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json({ ...ME, permissions: ['PEOPLE_VIEW', 'PEOPLE_LOGIN_EMAIL'] }),
      'GET /api/v1/people/p1': () => json(person),
      [PUT]: () => problem(429, 'RATE_LIMITED', { limit: 'account-mail', retryAfterSeconds: 7200 }),
    });
    await renderApp(<PersonScreen id="p1" />, { fetch: s.fetch });
    await press('person-change-email');
    await type('person-new-email', 'new@example.in');
    await press('person-email-confirm-yes');
    await press('person-email-save');
    expect(await screen.findByText(/Nothing was changed\. Please try again in about 2 hours\./)).toBeTruthy();
    expect(screen.getByTestId('person-email-form')).toBeTruthy();
  });

  it.each([
    ['himself', ['PEOPLE_VIEW', 'PEOPLE_LOGIN_EMAIL'], true, true],
    ['another role', ['PEOPLE_VIEW'], false, false],
  ])('no form for %s', async (_, permissions, self, link) => {
    await renderApp(<PersonScreen id="p1" />, { fetch: server(permissions, self).fetch });
    await screen.findByTestId('person-email');
    expect(screen.queryByTestId('person-change-email')).toBeNull();
    expect(screen.queryAllByTestId('person-own-email')).toHaveLength(link ? 1 : 0);
  });
});
