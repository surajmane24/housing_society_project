import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { Alert, type AlertButton } from 'react-native';
import { fakeServer, json, ME, problem } from '@/test/server';
import { renderApp } from '@/test/renderApp';
import { PersonScreen } from './PersonScreen';

const mockReplace = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ replace: mockReplace, push: jest.fn() }) }));

const ID = '00000000-0000-4000-8000-000000000777';
const ALL = [
  'PROFILE_OWN',
  'SESSION_OWN',
  'PEOPLE_VIEW',
  'PEOPLE_VIEW_MOBILE',
  'PEOPLE_INVITE',
  'PEOPLE_EDIT',
  'PEOPLE_DEACTIVATE',
];
const viewer = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'PEOPLE_VIEW'] };
const admin = { ...ME, permissions: ALL };
const person = (extra: Record<string, unknown> = {}) => ({
  id: ID,
  name: 'Eva Menon',
  maskedMobile: '+91 ******4321',
  mobile: '+919876544321',
  flatLabels: ['C-3'],
  residences: [] as unknown[],
  roles: ['OWNER'],
  status: 'ACTIVE',
  invitedAt: '2026-12-01T05:00:00Z',
  invitedByName: 'Asha Patil',
  self: false,
  version: 4,
  ...extra,
});
function setup(me: object, p: object, routes: Record<string, (r: Request) => Response> = {}) {
  return fakeServer({ 'GET /api/v1/me': () => json(me), [`GET /api/v1/people/${ID}`]: () => json(p), ...routes });
}
const body = (s: ReturnType<typeof setup>, key: string) => s.calls.find((c) => c.key === key)?.body;
/** Presses the last button of the question that the screen asked with Alert.alert (the confirming one). */
function confirmQuestion(spy: jest.SpiedFunction<typeof Alert.alert>) {
  const buttons = spy.mock.calls.at(-1)![2] as AlertButton[];
  return act(async () => buttons.at(-1)!.onPress?.());
}
let alertSpy: jest.SpiedFunction<typeof Alert.alert>;
beforeEach(() => {
  mockReplace.mockClear();
  alertSpy = jest.spyOn(Alert, 'alert').mockImplementation(() => undefined);
});
afterEach(() => alertSpy.mockRestore());

describe('person on the phone (S-7)', () => {
  it('B-089 (AC-B089.7): a Society Admin finds these actions and none that frees a number', async () => {
    const s = setup({ ...admin, permissions: [...ALL, 'PEOPLE_LOGIN_EMAIL'] }, person());
    await renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    await screen.findByTestId('person-deactivate');
    const actions = screen.getAllByRole('button').map((b) => b.props.testID);
    expect(actions).toEqual([
      'person-edit',
      'person-change-mobile',
      'person-change-email',
      'person-deactivate',
      'person-back',
    ]);
  });

  it('a viewer without the number right sees it masked and no buttons', async () => {
    const s = setup(viewer, person({ mobile: undefined }));
    await renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    expect((await screen.findByTestId('person-name')).props.children).toBe('Eva Menon');
    expect(screen.getByTestId('person-mobile').props.children).toBe('+91 ******4321');
    expect(screen.getByText(/shown to the Society Admin and the Treasurer only/)).toBeTruthy();
    expect(screen.queryByTestId('person-edit')).toBeNull();
    expect(screen.queryByTestId('person-deactivate')).toBeNull();
  });

  it('shows "not found" for a person of another society', async () => {
    const s = setup(viewer, {}, { [`GET /api/v1/people/${ID}`]: () => problem(404, 'NOT_FOUND') });
    await renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    expect(await screen.findByText('This person could not be loaded.')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('person-back'));
    expect(mockReplace).toHaveBeenCalledWith('/people');
  });

  it('deactivates only after the question (AC-6.3), with the version that was shown (AC-6.7)', async () => {
    const s = setup(admin, person(), {
      [`POST /api/v1/people/${ID}/deactivate`]: () => json(person({ status: 'DEACTIVATED', version: 5 })),
    });
    await renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('person-deactivate'));
    expect(alertSpy.mock.calls.at(-1)![0]).toBe('Deactivate Eva Menon?');
    expect(s.count(`POST /api/v1/people/${ID}/deactivate`)).toBe(0);
    await confirmQuestion(alertSpy);
    await waitFor(() => expect(screen.getByTestId('person-status').props.children).toBe('Deactivated'));
    expect(body(s, `POST /api/v1/people/${ID}/deactivate`)).toEqual({ version: 4 });
    expect(await screen.findByTestId('person-reactivate')).toBeTruthy();
  });

  it('offers no deactivate and no change of number for myself, and locks the roles (AC-6.5)', async () => {
    const s = setup(admin, person({ self: true }));
    await renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    await screen.findByText('This is you');
    expect(screen.queryByTestId('person-deactivate')).toBeNull();
    expect(screen.queryByTestId('person-change-mobile')).toBeNull();
    await fireEvent.press(screen.getByTestId('person-edit'));
    expect((await screen.findByTestId('edit-roles-TREASURER')).props.accessibilityState.disabled).toBe(true);
  });

  it('renews and cancels an invite; a cancel returns to the list (AC-5.7, 5.8)', async () => {
    const s = setup(admin, person({ status: 'INVITE_EXPIRED', inviteValidUntil: '2026-11-30T05:00:00Z' }), {
      [`POST /api/v1/people/${ID}/invite/renew`]: () => json(person({ status: 'INVITED', version: 5 })),
      [`POST /api/v1/people/${ID}/invite/cancel`]: () => new Response(null, { status: 204 }),
    });
    await renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('person-renew'));
    await confirmQuestion(alertSpy);
    await waitFor(() => expect(s.count(`POST /api/v1/people/${ID}/invite/renew`)).toBe(1));
    // the button is also there before the answer: wait for it, or the old version is sent
    await waitFor(() => expect(screen.getByTestId('person-status').props.children).toBe('Invited'));
    await fireEvent.press(await screen.findByTestId('person-cancel-invite'));
    await confirmQuestion(alertSpy);
    await waitFor(() => expect(mockReplace).toHaveBeenCalledWith('/people'));
    expect(body(s, `POST /api/v1/people/${ID}/invite/cancel`)).toEqual({ version: 5 });
  });

  it('edits with the version and shows the stale message when somebody else changed it first (AC-6.2, 6.7)', async () => {
    let stale = true;
    const s = setup(admin, person(), {
      [`PUT /api/v1/people/${ID}`]: () =>
        stale ? problem(409, 'CONCURRENT_MODIFICATION') : json(person({ name: 'Eva M.', version: 5 })),
    });
    await renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('person-edit'));
    await fireEvent.changeText(await screen.findByTestId('edit-name'), 'Eva M.');
    await fireEvent.press(screen.getByTestId('edit-roles-TREASURER'));
    await fireEvent.press(screen.getByTestId('edit-save'));
    expect(await screen.findByText(/Someone changed this/)).toBeTruthy();
    expect(body(s, `PUT /api/v1/people/${ID}`)).toEqual({
      name: 'Eva M.',
      roles: ['TREASURER'],
      version: 4,
    });
    stale = false;
    await fireEvent.press(screen.getByTestId('edit-save'));
    await waitFor(() => expect(screen.queryByTestId('person-edit-form')).toBeNull());
    expect((await screen.findByTestId('person-name')).props.children).toBe('Eva M.');
  });

  it('shows the flats of the person and "Not linked" for a resident without one; the edit form has committee roles only (F-003 AC-8.4, 10.3, 10.6)', async () => {
    const residences = [
      { flatId: 'f1', label: 'C-3', relation: 'OWNER', household: 'OWNER', movedInOn: '2020-01-05', current: true },
    ];
    const s = setup(admin, person({ residences }));
    await renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    expect(await screen.findByTestId('person-residences')).toBeTruthy();
    expect(screen.getByText('C-3 · Owner · 05-Jan-2020 · Current')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('person-edit'));
    expect(screen.queryByTestId('edit-roles-OWNER')).toBeNull();
    expect(screen.queryByTestId('edit-flat')).toBeNull();
  });

  it('shows "Not linked" with the old text for a resident who is not linked yet (AC-10.3)', async () => {
    const s = setup(admin, person({ flatLabels: [], legacyFlatLabel: 'Z 9' }));
    await renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    expect(await screen.findByText('Not linked: Z 9')).toBeTruthy();
  });

  it('changes the number after the question; a bad number is refused first; a taken number shows the server message (AC-6.6)', async () => {
    let taken = true;
    const s = setup(admin, person(), {
      [`PUT /api/v1/people/${ID}/mobile`]: () =>
        taken ? problem(409, 'MOBILE_NOT_AVAILABLE') : json(person({ mobile: '+919000000009', version: 5 })),
    });
    await renderApp(<PersonScreen id={ID} />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('person-change-mobile'));
    await fireEvent.changeText(await screen.findByTestId('new-mobile'), '123');
    await fireEvent.press(screen.getByTestId('new-mobile-submit'));
    await waitFor(() => expect(screen.getByTestId('new-mobile-error').props.children).toMatch(/valid Indian mobile/));
    expect(alertSpy).not.toHaveBeenCalled();
    await fireEvent.changeText(screen.getByTestId('new-mobile'), '9000000009');
    await fireEvent.press(screen.getByTestId('new-mobile-submit'));
    await waitFor(() => expect(alertSpy).toHaveBeenCalled());
    await confirmQuestion(alertSpy);
    expect(await screen.findByText('This mobile number cannot be used here.')).toBeTruthy();
    expect(body(s, `PUT /api/v1/people/${ID}/mobile`)).toEqual({ mobile: '+919000000009', version: 4 });
    taken = false;
    await fireEvent.press(screen.getByTestId('new-mobile-submit'));
    await waitFor(() => expect(alertSpy).toHaveBeenCalledTimes(2));
    await confirmQuestion(alertSpy);
    await waitFor(() => expect(screen.getByTestId('person-mobile').props.children).toBe('+919000000009'));
  });
});
