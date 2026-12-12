import { screen } from '@testing-library/react-native';
import { fakeServer, json, ME } from '@/test/server';
import { renderApp } from '@/test/renderApp';
import { PersonScreen } from './PersonScreen';

jest.mock('expo-router', () => ({ useRouter: () => ({ replace: jest.fn(), push: jest.fn() }) }));

/**
 * Tester (slice B): the roles of the table in requirements 4a on the phone screen of one person. A Treasurer sees the full
 * number but changes nothing; an expired invite offers renew and cancel to the admin only (AC-5.7, 5.8, 6.1).
 */
const ID = '00000000-0000-4000-8000-000000000888';
const base = ['PROFILE_OWN', 'SESSION_OWN', 'PEOPLE_VIEW'];
const treasurer = { ...ME, permissions: [...base, 'PEOPLE_VIEW_MOBILE'] };
const admin = {
  ...ME,
  permissions: [...base, 'PEOPLE_VIEW_MOBILE', 'PEOPLE_INVITE', 'PEOPLE_EDIT', 'PEOPLE_DEACTIVATE'],
};
const person = (extra: Record<string, unknown> = {}) => ({
  id: ID,
  name: 'Eva Menon',
  maskedMobile: '+91 ******4321',
  mobile: '+919876544321',
  flatLabels: ['C-3'],
  residences: [] as unknown[],
  roles: ['TENANT'],
  status: 'INVITE_EXPIRED',
  invitedAt: '2026-10-01T05:00:00Z',
  inviteValidUntil: '2026-10-31T05:00:00Z',
  invitedByName: 'Asha Patil',
  self: false,
  version: 2,
  ...extra,
});
const setup = (me: object, p: object) =>
  fakeServer({ 'GET /api/v1/me': () => json(me), [`GET /api/v1/people/${ID}`]: () => json(p) });

describe('person on the phone, by role (tester)', () => {
  it('a Treasurer sees the full number and gets no button at all, also not for an expired invite', async () => {
    const s = setup(treasurer, person());
    await renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    expect((await screen.findByTestId('person-mobile')).props.children).toBe('+919876544321');
    expect(screen.queryByText(/shown to the Society Admin and the Treasurer only/)).toBeNull();
    for (const id of [
      'person-edit',
      'person-change-mobile',
      'person-renew',
      'person-cancel-invite',
      'person-deactivate',
    ])
      expect(screen.queryByTestId(id)).toBeNull();
  });

  it('the admin gets renew and cancel for an expired invite, and no deactivate', async () => {
    const s = setup(admin, person());
    await renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    expect(await screen.findByTestId('person-renew')).toBeTruthy();
    expect(screen.getByTestId('person-cancel-invite')).toBeTruthy();
    expect(screen.queryByTestId('person-deactivate')).toBeNull();
    expect(screen.queryByTestId('person-reactivate')).toBeNull();
  });

  it('a deactivated person offers reactivate to the admin and no renew', async () => {
    const s = setup(admin, person({ status: 'DEACTIVATED', inviteValidUntil: null }));
    await renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    expect(await screen.findByTestId('person-reactivate')).toBeTruthy();
    expect(screen.queryByTestId('person-renew')).toBeNull();
  });
});
