import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { ChangeEmailForm } from '@/components/people/ChangeEmailForm';
import { PersonScreen } from '@/components/people/PersonScreen';
import { fakeServer, json, ME, problem, renderApp, router } from '@/test/renderApp';
import { ChangeEmailScreen } from './ChangeEmailScreen';

const BASE = '/api/v1/me/login-email/change';
const state =
  (step: string, hasAddress = true) =>
  () =>
    json({ step, hasAddress });
const me = { 'GET /api/v1/me': () => json(ME) };

describe('S-62: my login address (F-025 US-8)', () => {
  it('a code from the old mailbox, then one from the new one; then it says what happened', async () => {
    const server = fakeServer({
      ...me,
      [`GET ${BASE}`]: state('NONE'),
      [`POST ${BASE}`]: state('PROVE_CURRENT'),
      [`POST ${BASE}/current-code`]: state('ENTER_NEW'),
      [`POST ${BASE}/new-address`]: state('PROVE_NEW'),
      [`POST ${BASE}/new-code`]: () => json({ ...ME, email: 'new@example.in' }),
    });
    const user = userEvent.setup();
    renderApp(<ChangeEmailScreen />, { fetch: server.fetch });
    expect(await screen.findByText(/Your login codes go to asha@example.com/)).toBeInTheDocument();
    expect(screen.getByTestId('lost-mailbox')).toHaveTextContent(
      'Cannot read that mailbox any more? Ask your Society Admin to change the address.',
    );
    expect(screen.queryByLabelText('New e-mail address')).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Send a code to my current address' }));
    expect(await screen.findByText(/We sent a code to your current e-mail address\./)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /^Send again in/ })).toBeDisabled();
    await user.click(screen.getByRole('button', { name: 'Continue' }));
    expect(await screen.findByText('Enter the 6 digits of the code')).toBeInTheDocument();
    expect(server.count(`POST ${BASE}/current-code`)).toBe(0);
    await user.type(screen.getByLabelText('Code from the current address'), '123456');
    await user.click(screen.getByRole('button', { name: 'Continue' }));

    const address = await screen.findByLabelText('New e-mail address');
    expect(screen.getByTestId('change-email-step')).toHaveTextContent('Step 2 of 2');
    expect(screen.getByText('Everyone who can read this mailbox can log in as you.')).toBeInTheDocument();
    expect(screen.getByText('Other devices will be logged out.')).toBeInTheDocument();
    await user.type(address, 'nope');
    await user.click(screen.getByRole('button', { name: 'Send code' }));
    expect(await screen.findByText('Enter a valid email address')).toBeInTheDocument();
    await user.clear(address);
    await user.type(address, 'new@example.in');
    await user.click(screen.getByRole('button', { name: 'Send code' }));
    await user.type(await screen.findByLabelText('Code from the new address'), '654321');
    await user.click(screen.getByRole('button', { name: 'Change address' }));
    expect(await screen.findByTestId('change-email-done')).toHaveTextContent(
      'Your login codes now go to new@example.in.',
    );
    expect(screen.getByText(/The old and the new address get an e-mail/)).toBeInTheDocument();
    expect(server.calls.find((c) => c.key === `POST ${BASE}/new-code`)!.body).toEqual({
      email: 'new@example.in',
      code: '654321',
    });
  });

  it('without an address it starts with the new one and has no second step', async () => {
    renderApp(<ChangeEmailScreen />, {
      fetch: fakeServer({
        'GET /api/v1/me': () => json({ ...ME, email: undefined }),
        [`GET ${BASE}`]: state('ENTER_NEW', false),
      }).fetch,
    });
    expect(await screen.findByLabelText('New e-mail address')).toBeInTheDocument();
    expect(screen.getByText(/You have no e-mail address yet/)).toBeInTheDocument();
    expect(screen.queryByTestId('change-email-step')).not.toBeInTheDocument();
    expect(screen.queryByText('Other devices will be logged out.')).not.toBeInTheDocument();
  });

  it('opens at the step where the server is, and shows a refusal of the sharing rules at the address (AC-11.7)', async () => {
    let step = 'PROVE_NEW';
    const text = 'This e-mail address is already used by the most people allowed in your society. Use another address.';
    const server = fakeServer({
      ...me,
      [`GET ${BASE}`]: () => json({ step, hasAddress: true }),
      [`POST ${BASE}/new-code`]: () => {
        step = 'ENTER_NEW';
        return problem(409, 'EMAIL_SHARE_LIMIT', {
          fieldErrors: [{ field: 'email', code: 'EMAIL_SHARE_LIMIT', message: text }],
        });
      },
    });
    const user = userEvent.setup();
    renderApp(<ChangeEmailScreen />, { fetch: server.fetch });
    await user.type(await screen.findByLabelText('New e-mail address'), 'full@example.in');
    await user.type(screen.getByLabelText('Code from the new address'), '654321');
    await user.click(screen.getByRole('button', { name: 'Change address' }));
    await waitFor(() => expect(screen.getByLabelText('New e-mail address')).toHaveAttribute('aria-invalid', 'true'));
    expect(screen.getByRole('alert').textContent).toMatch(/used by|most people|another address/i);
    expect(screen.queryByLabelText('Code from the new address')).not.toBeInTheDocument();
  });

  it('a wrong code says how many tries are left; the limit of a day says so', async () => {
    const server = fakeServer({
      ...me,
      [`GET ${BASE}`]: state('PROVE_CURRENT'),
      [`POST ${BASE}/current-code`]: () => problem(400, 'EMAIL_CODE_WRONG', { triesLeft: 4 }),
      [`POST ${BASE}`]: () => problem(429, 'RATE_LIMITED', { limit: 'EMAIL_CHANGE', retryAfterSeconds: 7200 }),
    });
    const user = userEvent.setup();
    renderApp(<ChangeEmailScreen />, { fetch: server.fetch });
    await user.type(await screen.findByLabelText('Code from the current address'), '111111');
    await user.click(screen.getByRole('button', { name: 'Continue' }));
    expect(await screen.findByText(/4/, { selector: '[role=alert] *, [role=alert]' })).toBeInTheDocument();
    expect(screen.getByLabelText('Code from the current address')).toHaveValue('');
    await user.click(screen.getByRole('button', { name: 'Send again' }));
    expect(await screen.findByText(/You started this change too often today/)).toBeInTheDocument();
  });

  it('no place for the code today: it says so and stays where it is (B-091)', async () => {
    renderApp(<ChangeEmailScreen />, {
      fetch: fakeServer({
        ...me,
        [`GET ${BASE}`]: state('NONE'),
        [`POST ${BASE}`]: () => problem(429, 'RATE_LIMITED', { limit: 'account-mail', retryAfterSeconds: 7200 }),
      }).fetch,
    });
    await userEvent.setup().click(await screen.findByRole('button', { name: 'Send a code to my current address' }));
    expect(
      await screen.findByText(/^No more codes for an address change can be sent today\. Nothing was changed\./),
    ).toBeInTheDocument();
    expect(screen.queryByLabelText('Code from the current address')).not.toBeInTheDocument();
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
    const user = userEvent.setup();
    renderApp(<ChangeEmailScreen />, { fetch: server.fetch });
    await user.type(await screen.findByLabelText('New e-mail address'), 'new@example.in');
    await user.click(screen.getByRole('button', { name: 'Send code' }));
    await user.type(await screen.findByLabelText('Code from the new address'), '654321');
    await user.click(screen.getByRole('button', { name: 'Change address' }));
    expect(await screen.findByText(/Nothing was changed\. Please try again in about 2 hours\./)).toBeInTheDocument();
    expect(screen.queryByTestId('change-email-done')).not.toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'Send a code to my current address' })).toBeInTheDocument();
    expect(screen.queryByLabelText('Code from the new address')).not.toBeInTheDocument();
    expect(screen.getByText(/Nothing was changed\. Please try again in about 2 hours\./)).toBeInTheDocument();
  });

  it('Cancel ends the change on the server and goes back to the profile', async () => {
    const server = fakeServer({
      ...me,
      [`GET ${BASE}`]: state('PROVE_CURRENT'),
      [`DELETE ${BASE}`]: () => new Response(null, { status: 204 }),
    });
    renderApp(<ChangeEmailScreen />, { fetch: server.fetch });
    await userEvent.setup().click(await screen.findByRole('button', { name: 'Cancel' }));
    await waitFor(() => expect(router.push).toHaveBeenCalledWith('/profile'));
    expect(server.count(`DELETE ${BASE}`)).toBe(1);
  });
});

describe('S-7: the address of somebody else (F-025 US-9)', () => {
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

  it('says what follows, needs the tick and sends the version (AC-9.3)', async () => {
    const server = fakeServer({ [PUT]: () => json({ ...person, email: 'new@example.in', version: 8 }) });
    const user = userEvent.setup();
    let done = 0;
    renderApp(<ChangeEmailForm person={person as never} onDone={() => done++} />, { fetch: server.fetch });
    const form = await screen.findByTestId('person-email-form');
    expect(form).toHaveTextContent('All sessions of this person end.');
    expect(form).toHaveTextContent('The next login code goes to the new address.');
    expect(form).toHaveTextContent('The old and the new address are both told');
    await user.type(screen.getByLabelText('New e-mail address'), 'new@example.in');
    await user.click(screen.getByRole('button', { name: 'Change address' }));
    expect(await screen.findByText('Please tick this box first')).toBeInTheDocument();
    expect(server.count(PUT)).toBe(0);
    await user.click(screen.getByRole('checkbox'));
    await user.click(screen.getByRole('button', { name: 'Change address' }));
    await waitFor(() => expect(done).toBe(1));
    expect(server.calls.find((c) => c.key === PUT)!.body).toEqual({
      email: 'new@example.in',
      version: 7,
      confirmed: true,
    });
  });

  it('no place for the message to the old mailbox: the form says that nothing was changed and when to try again (B-113)', async () => {
    const server = fakeServer({
      [PUT]: () => problem(429, 'RATE_LIMITED', { limit: 'account-mail', retryAfterSeconds: 7200 }),
    });
    const user = userEvent.setup();
    let done = 0;
    renderApp(<ChangeEmailForm person={person as never} onDone={() => done++} />, { fetch: server.fetch });
    await user.type(await screen.findByLabelText('New e-mail address'), 'new@example.in');
    await user.click(screen.getByRole('checkbox'));
    await user.click(screen.getByRole('button', { name: 'Change address' }));
    expect(await screen.findByText(/Nothing was changed\. Please try again in about 2 hours\./)).toBeInTheDocument();
    expect(done).toBe(0);
  });

  it.each([
    ['a Society Admin for somebody else', ['PEOPLE_VIEW', 'PEOPLE_LOGIN_EMAIL'], false, true, false],
    [
      'a Society Admin for himself: only the link to his profile (AC-9.7)',
      ['PEOPLE_VIEW', 'PEOPLE_LOGIN_EMAIL'],
      true,
      false,
      true,
    ],
    ['any other role', ['PEOPLE_VIEW'], false, false, false],
  ])('%s', async (_, permissions, self, button, link) => {
    const server = fakeServer({
      'GET /api/v1/me': () => json({ ...ME, permissions }),
      'GET /api/v1/people/p1': () => json({ ...person, self }),
    });
    renderApp(<PersonScreen id="p1" />, { fetch: server.fetch });
    await screen.findByTestId('person-email');
    expect(screen.queryAllByRole('button', { name: 'Change e-mail address' })).toHaveLength(button ? 1 : 0);
    expect(screen.queryAllByRole('link', { name: 'Change my e-mail address' })).toHaveLength(link ? 1 : 0);
  });
});
