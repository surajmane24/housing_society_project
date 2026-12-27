import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { Share } from 'react-native';
import { fakeServer, json, ME, problem } from '@/test/server';
import { renderApp } from '@/test/renderApp';
import { InviteScreen } from './InviteScreen';

const mockPush = jest.fn();
const mockReplace = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush, replace: mockReplace, back: jest.fn() }) }));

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

async function fill(v: { name?: string; mobile?: string; email?: string; roles?: string[] }) {
  await screen.findByTestId('invite-name');
  if (v.name !== undefined) await fireEvent.changeText(screen.getByTestId('invite-name'), v.name);
  if (v.mobile !== undefined) await fireEvent.changeText(screen.getByTestId('invite-mobile'), v.mobile);
  await fireEvent.changeText(screen.getByTestId('invite-email'), v.email ?? 'kavita@example.in');
  for (const role of v.roles ?? []) await fireEvent.press(screen.getByTestId(`invite-roles-${role}`));
}
const submit = async () => fireEvent.press(screen.getByTestId('invite-submit'));

beforeEach(() => {
  mockPush.mockClear();
  mockReplace.mockClear();
});

describe('invite on the phone (AC-5.1 to 5.5)', () => {
  it('offers the committee roles only; residents are added on the flat (AC-5.3, F-003 AC-10.6)', async () => {
    await renderApp(<InviteScreen />, { fetch: fakeServer({ 'GET /api/v1/me': () => json(admin) }).fetch });
    await screen.findByTestId('invite-name');
    expect(screen.getAllByRole('checkbox').map((c) => c.props.accessibilityLabel)).toEqual([
      'Society Admin',
      'Treasurer',
      'Committee member',
    ]);
    expect(screen.getByTestId('residents-on-flat')).toBeTruthy();
    expect(screen.queryByTestId('invite-flat')).toBeNull();
  });

  it('shows errors on the fields and sends nothing for missing data or a bad number (AC-5.1)', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'POST /api/v1/people': () => json(created, 201) });
    await renderApp(<InviteScreen />, { fetch: s.fetch });
    await screen.findByTestId('invite-name');
    await submit();
    expect(await screen.findByTestId('invite-name-error')).toBeTruthy();
    expect(screen.getByText('Choose at least one role')).toBeTruthy();
    await fill({ name: 'Kavita Rao', mobile: '12345', roles: ['TREASURER'] });
    await submit();
    await waitFor(() =>
      expect(screen.getByTestId('invite-mobile-error').props.children).toMatch(/valid Indian mobile/),
    );
    expect(s.count('POST /api/v1/people')).toBe(0);
  });

  it('a committee role needs no flat, none is sent and the number is sent in the +91 form', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/people': () => json({ ...created, roles: ['TREASURER'] }, 201),
    });
    await renderApp(<InviteScreen />, { fetch: s.fetch });
    await fill({ name: 'Kavita Rao', mobile: '98765 43210', roles: ['TREASURER'] });
    await submit();
    await screen.findByTestId('invite-saved');
    expect(s.calls.find((c) => c.key === 'POST /api/v1/people')!.body).toEqual({
      name: 'Kavita Rao',
      mobile: '+919876543210',
      email: 'kavita@example.in',
      roles: ['TREASURER'],
    });
  });

  it('after saving it offers the invitation text and shares it (AC-5.5)', async () => {
    const share = jest.spyOn(Share, 'share').mockResolvedValue({ action: Share.sharedAction, activityType: undefined });
    const s = fakeServer({ 'GET /api/v1/me': () => json(admin), 'POST /api/v1/people': () => json(created, 201) });
    await renderApp(<InviteScreen />, { fetch: s.fetch });
    await fill({ name: 'Kavita Rao', mobile: '9876543210', roles: ['TREASURER'] });
    await submit();
    await screen.findByTestId('invite-saved');
    const text =
      'You are invited to Green Meadows Society on HSP. Open http://localhost:3000 and log in with this mobile number; the code comes to the e-mail address you gave the committee.';
    expect(screen.getByTestId('invite-text').props.children).toBe(text);
    await fireEvent.press(screen.getByTestId('invite-share'));
    expect(share).toHaveBeenCalledWith({ message: text });
    expect(await screen.findByText('Invitation text copied')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('invite-to-list'));
    expect(mockReplace).toHaveBeenCalledWith('/people');
    await fireEvent.press(screen.getByTestId('invite-another'));
    expect((await screen.findByTestId('invite-name')).props.value).toBe('');
    share.mockRestore();
  });

  it('a number of my society is refused with the name and a link to that entry (AC-5.4)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/people': () =>
        problem(409, 'MOBILE_IN_USE', { existingPersonId: 'abc-1', existingName: 'Existing Eva' }),
    });
    await renderApp(<InviteScreen />, { fetch: s.fetch });
    await fill({ name: 'Kavita Rao', mobile: '9876543210', roles: ['TREASURER'] });
    await submit();
    expect(await screen.findByText(/already belongs to Existing Eva/)).toBeTruthy();
    await fireEvent.press(screen.getByTestId('invite-open-existing'));
    expect(mockPush).toHaveBeenCalledWith('/people/abc-1');
  });

  it('a number of another society gets the neutral text without any name', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'POST /api/v1/people': () => problem(409, 'MOBILE_NOT_AVAILABLE'),
    });
    await renderApp(<InviteScreen />, { fetch: s.fetch });
    await fill({ name: 'Kavita Rao', mobile: '9876543210', roles: ['TREASURER'] });
    await submit();
    expect(await screen.findByText('This mobile number cannot be used here.')).toBeTruthy();
    expect(screen.queryByTestId('invite-open-existing')).toBeNull();
  });
});
