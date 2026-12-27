import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { InviteScreen } from './InviteScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'PEOPLE_VIEW', 'PEOPLE_INVITE'] };
const created = {
  id: '00000000-0000-4000-8000-000000000555',
  name: 'Kavita Rao',
  maskedMobile: '+91 ******3210',
  roles: ['OWNER'],
  status: 'INVITED',
  invitedAt: '2026-12-12T05:00:00Z',
  self: false,
  version: 0,
};

async function fill(
  user: ReturnType<typeof userEvent.setup>,
  values: { name?: string; mobile?: string; email?: string; roles?: string[] },
) {
  if (values.name !== undefined) await user.type(await screen.findByLabelText('Name'), values.name);
  if (values.mobile !== undefined) await user.type(screen.getByLabelText('Mobile number'), values.mobile);
  await user.type(screen.getByLabelText('E-mail address'), values.email ?? 'kavita@example.in');
  for (const role of values.roles ?? []) await user.click(screen.getByRole('checkbox', { name: role }));
}

describe('invite screen (AC-5.1 to 5.5)', () => {
  it('asks for the committee roles only; residents are added on the flat (AC-5.3, F-003 AC-10.6)', async () => {
    renderApp(<InviteScreen />, { fetch: fakeServer({ 'GET /api/v1/me': () => json(admin) }).fetch });
    await screen.findByLabelText('Name');
    expect(screen.getAllByRole('checkbox').map((c) => (c as HTMLInputElement).value)).toEqual([
      'SOCIETY_ADMIN',
      'TREASURER',
      'COMMITTEE_MEMBER',
    ]);
    expect(screen.getByTestId('residents-on-flat')).toHaveTextContent('Residents are added on the flat, not here.');
    expect(screen.getByRole('link', { name: 'Go to flats' })).toHaveAttribute('href', '/flats');
    expect(screen.queryByLabelText('Flat')).not.toBeInTheDocument();
  });

  it('shows an error on the field and sends nothing for a missing role, name or a bad number (AC-5.1)', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'POST /api/v1/people': () => json(created, 201) });
    const user = userEvent.setup();
    renderApp(<InviteScreen />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'Invite' }));
    expect(await screen.findByText('This field is required', { selector: '#name-error' })).toBeInTheDocument();
    expect(screen.getByText('Choose at least one role')).toBeInTheDocument();
    expect(screen.getByText('This field is required', { selector: '#email-error' })).toBeInTheDocument();
    await fill(user, { name: 'Kavita Rao', mobile: '12345', roles: ['Treasurer'] });
    await user.click(screen.getByRole('button', { name: 'Invite' }));
    expect(await screen.findByText(/Enter a valid Indian mobile number/)).toBeInTheDocument();
    expect(s.count('POST /api/v1/people')).toBe(0);
  });

  it('a committee role needs no flat and none is sent', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/people': () => json({ ...created, roles: ['TREASURER'] }, 201),
    });
    const user = userEvent.setup();
    renderApp(<InviteScreen />, { fetch: s.fetch });
    await fill(user, { name: 'Kavita Rao', mobile: '98765 43210', roles: ['Treasurer'] });
    await user.click(screen.getByRole('button', { name: 'Invite' }));
    await screen.findByText('Invitation saved');
    expect(s.calls.find((c) => c.key === 'POST /api/v1/people')!.body).toEqual({
      name: 'Kavita Rao',
      mobile: '+919876543210',
      email: 'kavita@example.in',
      roles: ['TREASURER'],
    });
  });

  it('after saving it offers the invitation text with the society and the address, and copies it (AC-5.5)', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'POST /api/v1/people': () => json(created, 201) });
    const user = userEvent.setup();
    renderApp(<InviteScreen />, { fetch: s.fetch });
    await fill(user, { name: 'Kavita Rao', mobile: '9876543210', roles: ['Treasurer'] });
    await user.click(screen.getByRole('button', { name: 'Invite' }));
    expect(await screen.findByText('Invitation saved')).toBeInTheDocument();
    const text =
      'You are invited to Green Meadows Society on HSP. Open http://localhost:3000 and log in with this mobile number; the code comes to the e-mail address you gave the committee.';
    expect(screen.getByTestId('invite-text')).toHaveTextContent(text);
    await user.click(screen.getByRole('button', { name: 'Copy invitation text' }));
    await waitFor(() => expect(screen.getByText('Invitation text copied')).toBeInTheDocument());
    expect(await navigator.clipboard.readText()).toBe(text);
    expect(screen.getByRole('link', { name: 'Back to the list' })).toHaveAttribute('href', '/people');
    await user.click(screen.getByRole('button', { name: 'Invite another person' }));
    expect(await screen.findByLabelText('Name')).toHaveValue('');
  });

  it('a number of my society is refused with the name and a link to that entry (AC-5.4)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/people': () =>
        problem(409, 'MOBILE_IN_USE', { existingPersonId: 'abc-1', existingName: 'Existing Eva' }),
    });
    const user = userEvent.setup();
    renderApp(<InviteScreen />, { fetch: s.fetch });
    await fill(user, { name: 'Kavita Rao', mobile: '9876543210', roles: ['Treasurer'] });
    await user.click(screen.getByRole('button', { name: 'Invite' }));
    expect(await screen.findByText(/already belongs to Existing Eva/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Person' })).toHaveAttribute('href', '/people/abc-1');
  });

  it('a number of another society gets the neutral text, without any name', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/people': () => problem(409, 'MOBILE_NOT_AVAILABLE'),
    });
    const user = userEvent.setup();
    renderApp(<InviteScreen />, { fetch: s.fetch });
    await fill(user, { name: 'Kavita Rao', mobile: '9876543210', roles: ['Treasurer'] });
    await user.click(screen.getByRole('button', { name: 'Invite' }));
    expect(await screen.findByText('This mobile number cannot be used here.')).toBeInTheDocument();
  });

  it('has a field for e-mail addresses and shows a refusal by the sharing rules on it (F-025 AC-6.1, 11.7, 15.5)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/people': () =>
        problem(409, 'EMAIL_COMMITTEE_SHARED', {
          fieldErrors: [{ field: 'email', messageKey: 'validation.emailCommitteeShared', message: 'x' }],
        }),
    });
    const user = userEvent.setup();
    renderApp(<InviteScreen />, { fetch: s.fetch });
    expect(await screen.findByLabelText('E-mail address')).toHaveAttribute('type', 'email');
    await fill(user, { name: 'Kavita Rao', mobile: '9876543210', email: 'family@example.in', roles: ['Treasurer'] });
    await user.click(screen.getByRole('button', { name: 'Invite' }));
    expect(
      await screen.findByText('A person with a committee role cannot share an e-mail address. Use another one.', {
        selector: '#email-error',
      }),
    ).toBeInTheDocument();
  });
});
