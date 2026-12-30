import { act, fireEvent, screen, waitFor } from '@testing-library/react-native';
import { Alert, type AlertButton } from 'react-native';
import { FlatScreen } from '@/components/structure/FlatScreen';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME, problem } from '@/test/server';
import { HomeScreen } from '@/components/home/HomeScreen';
import { LinkFormScreen } from './LinkForms';
import { LinkResidentsScreen } from './LinkResidentsScreen';
import { MyFlatScreen } from './MyFlatScreen';

jest.setTimeout(30000);
const mockPush = jest.fn();
const mockReplace = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush, replace: mockReplace, back: jest.fn() }) }));

const FLAT = '00000000-0000-4000-8000-000000000201';
const BASE = ['PROFILE_OWN', 'SESSION_OWN', 'FLATS_VIEW'];
const manager = { ...ME, permissions: [...BASE, 'RESIDENTS_MANAGE', 'PEOPLE_VIEW'] };
const viewer = { ...ME, permissions: BASE };
const link = (n: number, extra: Record<string, unknown> = {}) => ({
  linkId: `l${n}`,
  memberId: `m${n}`,
  name: `Resident ${n}`,
  maskedMobile: `+91 ******000${n}`,
  relation: 'OWNER',
  household: 'OWNER',
  primary: n === 1,
  memberStatus: 'ACTIVE',
  addedOn: '2026-12-01',
  movedInOn: '2020-01-05',
  version: n,
  ...extra,
});
const flat = (extra: Record<string, unknown> = {}) => ({
  id: FLAT,
  label: 'A-302',
  wing: { id: 'w', code: 'A' },
  number: '302',
  floor: 3,
  type: 'TWO_BHK',
  use: 'RESIDENTIAL',
  area: '850.50',
  areaBasis: 'CARPET',
  ownerLivesHere: true,
  occupancy: 'OWNER_OCCUPIED',
  hasHistory: false,
  ownerHousehold: { members: [link(1), link(2)] },
  version: 4,
  ...extra,
});
const setup = (me: unknown, f: unknown, routes: Record<string, (r: Request) => Response> = {}) =>
  fakeServer({ 'GET /api/v1/me': () => json(me), [`GET /api/v1/flats/${FLAT}`]: () => json(f), ...routes });
const body = (s: ReturnType<typeof fakeServer>, key: string) => s.calls.find((c) => c.key === key)?.body;
const confirmQuestion = (spy: jest.SpiedFunction<typeof Alert.alert>) => {
  const buttons = spy.mock.calls.at(-1)![2] as AlertButton[];
  return act(async () => buttons.at(-1)!.onPress?.());
};

beforeEach(() => jest.clearAllMocks());

describe('households on the flat (S-13, phone)', () => {
  it('lists both households, the agreement and the buttons for somebody who manages residents', async () => {
    const tenancy = {
      tenancyId: 't1',
      movedInOn: '2024-02-01',
      agreementStart: '2024-02-01',
      agreementEnd: '2025-01-31',
      agreementExpired: true,
      policeVerification: 'DONE',
      version: 3,
      members: [link(3, { relation: 'TENANT', household: 'TENANT', primary: true })],
    };
    const s = setup(manager, flat({ tenantHousehold: tenancy }));
    await renderApp(<FlatScreen id={FLAT} />, { fetch: s.fetch });
    expect(await screen.findByTestId('owner-household')).toBeTruthy();
    expect(screen.getByText('Resident 3 · Primary')).toBeTruthy();
    expect(screen.getByTestId('tenancy-facts')).toBeTruthy();
    for (const id of ['add-owner', 'transfer', 'add-cotenant', 'move-out']) expect(screen.getByTestId(id)).toBeTruthy();
    await fireEvent.press(screen.getByTestId('transfer'));
    expect(mockPush).toHaveBeenCalledWith(`/flats/${FLAT}/transfer`);
  });

  it('shows who added a family member and when (AC-7.8, F-003/BUG-9)', async () => {
    const added = link(5, {
      relation: 'FAMILY',
      familyRelation: 'SON',
      addedByName: 'Asha Patil',
      addedOn: '2026-12-11T07:00:00Z',
    });
    const s = setup(manager, flat({ ownerHousehold: { members: [link(1), added] } }));
    await renderApp(<FlatScreen id={FLAT} />, { fetch: s.fetch });
    expect(await screen.findByTestId('added-by-l5')).toHaveTextContent('Added by Asha Patil on 11-Dec-2026');
    expect(screen.queryByTestId('added-by-l1')).toBeNull();
  });

  it('shows the lists but no buttons to somebody who may only view flats', async () => {
    await renderApp(<FlatScreen id={FLAT} />, { fetch: setup(viewer, flat()).fetch });
    expect(await screen.findByTestId('owner-household')).toBeTruthy();
    expect(screen.queryByTestId('add-owner')).toBeNull();
    expect(screen.queryByTestId('end-l1')).toBeNull();
  });

  it('ends a link with the date, the version of the link and the list of people who lose access', async () => {
    const s = setup(manager, flat(), {
      [`POST /api/v1/flats/${FLAT}/links/l2/end`]: () => json(flat()),
      [`POST /api/v1/flats/${FLAT}/end-preview`]: () =>
        json({ losingAccess: [{ memberId: 'm2', name: 'Resident 2' }] }),
    });
    await renderApp(<FlatScreen id={FLAT} />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('end-l2'));
    await fireEvent.changeText(screen.getByTestId('end-date'), '2026-12-10');
    expect(await screen.findByTestId('access-loss')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('end-confirm'));
    await waitFor(() => expect(s.count(`POST /api/v1/flats/${FLAT}/links/l2/end`)).toBe(1));
    expect(body(s, `POST /api/v1/flats/${FLAT}/links/l2/end`)).toEqual({ date: '2026-12-10', version: 2 });
  });

  it('removes a link by mistake only after the question', async () => {
    const alertSpy = jest.spyOn(Alert, 'alert').mockImplementation(() => undefined);
    const s = setup(manager, flat(), { [`DELETE /api/v1/flats/${FLAT}/links/l2`]: () => json({}, 200) });
    await renderApp(<FlatScreen id={FLAT} />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('mistake-l2'));
    expect(s.count(`DELETE /api/v1/flats/${FLAT}/links/l2`)).toBe(0);
    await confirmQuestion(alertSpy);
    await waitFor(() => expect(s.count(`DELETE /api/v1/flats/${FLAT}/links/l2`)).toBe(1));
    alertSpy.mockRestore();
  });
});

describe('forms of a household (S-14, S-15, phone)', () => {
  it('adds an owner: both fields are checked first, then the new person is sent with the flat version', async () => {
    const s = setup(manager, flat({ ownerHousehold: { members: [] } }), {
      [`POST /api/v1/flats/${FLAT}/owners`]: () => json({ link: link(1), invited: false }, 201),
    });
    await renderApp(<LinkFormScreen flatId={FLAT} kind="owner" />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('owner-person-new'));
    await fireEvent.press(screen.getByTestId('form-submit'));
    expect(await screen.findByTestId('owner-since-error')).toBeTruthy();
    expect(s.count(`POST /api/v1/flats/${FLAT}/owners`)).toBe(0);
    await fireEvent.changeText(screen.getByTestId('owner-person-name'), 'Kiran Patil');
    await fireEvent.changeText(screen.getByTestId('owner-person-mobile'), '98765 43210');
    await fireEvent.changeText(screen.getByTestId('owner-person-email'), 'new@example.in');
    await fireEvent.changeText(screen.getByTestId('owner-since'), '2020-01-05');
    await fireEvent.press(screen.getByTestId('form-submit'));
    await waitFor(() => expect(mockReplace).toHaveBeenCalledWith(`/flats/${FLAT}`));
    expect(body(s, `POST /api/v1/flats/${FLAT}/owners`)).toEqual({
      person: { name: 'Kiran Patil', mobile: '+919876543210', email: 'new@example.in' },
      ownerSince: '2020-01-05',
      flatVersion: 4,
    });
  });

  it('a new person gets the invitation text to share', async () => {
    const s = setup(manager, flat({ ownerHousehold: { members: [] } }), {
      [`POST /api/v1/flats/${FLAT}/owners`]: () => json({ link: link(1, { name: 'Kiran Patil' }), invited: true }, 201),
    });
    await renderApp(<LinkFormScreen flatId={FLAT} kind="owner" />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('owner-person-new'));
    await fireEvent.changeText(screen.getByTestId('owner-person-name'), 'Kiran Patil');
    await fireEvent.changeText(screen.getByTestId('owner-person-mobile'), '9876543210');
    await fireEvent.changeText(screen.getByTestId('owner-person-email'), 'new@example.in');
    await fireEvent.changeText(screen.getByTestId('owner-since'), '2020-01-05');
    await fireEvent.press(screen.getByTestId('form-submit'));
    expect(await screen.findByTestId('invite-text')).toBeTruthy();
  });

  it('transfers the flat with the date and a new owner, and shows who loses access', async () => {
    const s = setup(manager, flat(), {
      [`POST /api/v1/flats/${FLAT}/transfer`]: () => json(flat()),
      [`POST /api/v1/flats/${FLAT}/end-preview`]: () => json({ losingAccess: [] }),
    });
    await renderApp(<LinkFormScreen flatId={FLAT} kind="transfer" />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('new-owner-0-new'));
    await fireEvent.changeText(screen.getByTestId('new-owner-0-name'), 'Kiran Patil');
    await fireEvent.changeText(screen.getByTestId('new-owner-0-mobile'), '9876543210');
    await fireEvent.changeText(screen.getByTestId('new-owner-0-email'), 'new@example.in');
    await fireEvent.changeText(screen.getByTestId('transfer-date'), '2026-12-10');
    await fireEvent.press(screen.getByTestId('form-submit'));
    await waitFor(() => expect(s.count(`POST /api/v1/flats/${FLAT}/transfer`)).toBe(1));
    expect(body(s, `POST /api/v1/flats/${FLAT}/transfer`)).toEqual({
      date: '2026-12-10',
      newOwners: [{ name: 'Kiran Patil', mobile: '+919876543210', email: 'new@example.in' }],
      flatVersion: 4,
    });
  });

  it('shows the server message when the flat was changed meanwhile', async () => {
    const s = setup(manager, flat(), {
      [`POST /api/v1/flats/${FLAT}/owners`]: () => problem(409, 'CONCURRENT_MODIFICATION'),
    });
    await renderApp(<LinkFormScreen flatId={FLAT} kind="owner" />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('owner-person-new'));
    await fireEvent.changeText(screen.getByTestId('owner-person-name'), 'Kiran Patil');
    await fireEvent.changeText(screen.getByTestId('owner-person-mobile'), '9876543210');
    await fireEvent.changeText(screen.getByTestId('owner-person-email'), 'new@example.in');
    await fireEvent.changeText(screen.getByTestId('owner-since'), '2020-01-05');
    await fireEvent.press(screen.getByTestId('form-submit'));
    expect(await screen.findByText(/Someone changed this/)).toBeTruthy();
  });
});

const RESIDENT = {
  ...ME,
  roles: ['OWNER'],
  flatLabels: ['A-302'],
  permissions: ['PROFILE_OWN', 'SESSION_OWN', 'MY_FLAT'],
};
const mine = (extra: Record<string, unknown> = {}) => ({
  flatId: FLAT,
  label: 'A-302',
  wingName: 'North',
  floor: 3,
  type: 'TWO_BHK',
  area: '850.50',
  areaBasis: 'CARPET',
  myLinkId: 'l1',
  myRelation: 'OWNER',
  myHousehold: 'OWNER',
  primary: true,
  head: true,
  household: [link(1), link(2, { relation: 'FAMILY', familyRelation: 'SON' })],
  primaryOwnerName: 'Asha Patil',
  primaryOwnerMaskedMobile: '+91 ******0001',
  primaryTenantName: 'Nisha Iyer',
  primaryTenantMaskedMobile: '+91 ******6780',
  ...extra,
});

describe('my flat (S-18, phone)', () => {
  it('shows my household and only the masked number of the primary person of the other household', async () => {
    const s = setup(RESIDENT, {}, { 'GET /api/v1/my-flats': () => json([mine()]) });
    await renderApp(<MyFlatScreen />, { fetch: s.fetch });
    expect(await screen.findByTestId('my-flat-A-302')).toBeTruthy();
    expect(screen.getByText('Resident 2')).toBeTruthy();
    expect(screen.getByTestId('other-household')).toBeTruthy();
    expect(screen.getByText(/Nisha Iyer/)).toBeTruthy();
    expect(screen.queryByText(/Owner: Asha Patil/)).toBeNull();
  });

  it('shows the status of every person of my household (AC-9.1, F-003/BUG-10)', async () => {
    const s = setup(
      RESIDENT,
      {},
      { 'GET /api/v1/my-flats': () => json([mine({ household: [link(1), link(2, { memberStatus: 'INVITED' })] })]) },
    );
    await renderApp(<MyFlatScreen />, { fetch: s.fetch });
    await screen.findByTestId('my-flat-A-302');
    expect(screen.getAllByTestId('person-status').map((n) => n.props.children)).toEqual(['Active', 'Invited']);
  });

  it('a family member has no buttons to add or remove', async () => {
    const s = setup(RESIDENT, {}, { 'GET /api/v1/my-flats': () => json([mine({ head: false })]) });
    await renderApp(<MyFlatScreen />, { fetch: s.fetch });
    await screen.findByTestId('my-flat-A-302');
    expect(screen.queryByTestId('add-family')).toBeNull();
    expect(screen.queryByTestId('remove-l2')).toBeNull();
  });

  it('the head adds a family member; a number that is in HSP gets the neutral text (D-1)', async () => {
    let taken = true;
    const s = setup(
      RESIDENT,
      {},
      {
        'GET /api/v1/my-flats': () => json([mine()]),
        [`POST /api/v1/my-flats/${FLAT}/family`]: () =>
          taken ? problem(409, 'MOBILE_NOT_AVAILABLE') : json({ flat: mine(), invited: true }, 201),
      },
    );
    await renderApp(<MyFlatScreen />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('add-family'));
    await fireEvent.press(screen.getByTestId('fam-save'));
    expect(await screen.findByTestId('fam-name-error')).toBeTruthy();
    await fireEvent.changeText(screen.getByTestId('fam-name'), 'Kiran Patil');
    await fireEvent.changeText(screen.getByTestId('fam-mobile'), '98765 43210');
    await fireEvent.changeText(screen.getByTestId('fam-email'), 'new@example.in');
    await fireEvent.press(screen.getByTestId('fam-relation-SPOUSE'));
    await fireEvent.press(screen.getByTestId('fam-save'));
    expect(await screen.findByText('This mobile number cannot be added here. Ask the Society Admin.')).toBeTruthy();
    taken = false;
    await fireEvent.press(screen.getByTestId('fam-save'));
    expect(await screen.findByTestId('my-flat-invited')).toBeTruthy();
    expect(body(s, `POST /api/v1/my-flats/${FLAT}/family`)).toEqual({
      name: 'Kiran Patil',
      mobile: '+919876543210',
      email: 'new@example.in',
      familyRelation: 'SPOUSE',
    });
  });

  it('at the limit of a day it says how long to wait (F-025 AC-12.8)', async () => {
    const s = setup(
      RESIDENT,
      {},
      {
        'GET /api/v1/my-flats': () => json([mine()]),
        [`POST /api/v1/my-flats/${FLAT}/family`]: () =>
          problem(429, 'RATE_LIMITED', { limit: 'FAMILY_ADD', retryAfterSeconds: 7200 }),
      },
    );
    await renderApp(<MyFlatScreen />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('add-family'));
    await fireEvent.changeText(screen.getByTestId('fam-name'), 'Kiran Patil');
    await fireEvent.changeText(screen.getByTestId('fam-mobile'), '98765 43210');
    await fireEvent.changeText(screen.getByTestId('fam-email'), 'new@example.in');
    await fireEvent.press(screen.getByTestId('fam-relation-SPOUSE'));
    await fireEvent.press(screen.getByTestId('fam-save'));
    expect(
      await screen.findByText('You tried to add family members too often today. Please try again in about 2 hours.'),
    ).toBeTruthy();
  });

  it('removes a family member with the last day and the version of the link', async () => {
    const s = setup(
      RESIDENT,
      {},
      {
        'GET /api/v1/my-flats': () => json([mine()]),
        [`POST /api/v1/my-flats/${FLAT}/family/l2/end`]: () => json(mine()),
      },
    );
    await renderApp(<MyFlatScreen />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('remove-l2'));
    await fireEvent.changeText(screen.getByTestId('rm-date'), '2026-12-10');
    await fireEvent.press(screen.getByTestId('rm-confirm'));
    await waitFor(() => expect(s.count(`POST /api/v1/my-flats/${FLAT}/family/l2/end`)).toBe(1));
    expect(body(s, `POST /api/v1/my-flats/${FLAT}/family/l2/end`)).toEqual({ date: '2026-12-10', version: 2 });
  });
});

const proposal = (n: number, extra: Record<string, unknown> = {}) => ({
  memberId: `m${n}`,
  memberVersion: n,
  name: `Person ${n}`,
  maskedMobile: `+91 ******000${n}`,
  roles: ['OWNER'],
  legacyFlatLabel: `A 30${n}`,
  proposedFlat: { id: `f${n}`, label: `A-30${n}` },
  proposedRelation: 'OWNER',
  proposedHousehold: 'OWNER',
  matchCount: 1,
  droppedRoles: [],
  ...extra,
});
const page = (items: unknown[]) => ({ items, page: 0, size: 20, totalItems: items.length });

describe('link residents (S-16, phone)', () => {
  it('shows the proposal, disables the confirm without a flat, and confirms one person with his version', async () => {
    const s = setup(
      manager,
      {},
      {
        'GET /api/v1/flat-link-proposals': () =>
          json(page([proposal(1), proposal(2, { proposedFlat: undefined, matchCount: 0 })])),
        'POST /api/v1/flat-link-proposals/confirm': () => json({ linked: 1 }),
      },
    );
    await renderApp(<LinkResidentsScreen />, { fetch: s.fetch });
    expect(await screen.findByTestId('proposal-m1')).toBeTruthy();
    expect(screen.getByTestId('confirm-m2').props.accessibilityState.disabled).toBe(true);
    await fireEvent.press(screen.getByTestId('confirm-m1'));
    await waitFor(() => expect(s.count('POST /api/v1/flat-link-proposals/confirm')).toBe(1));
    expect(body(s, 'POST /api/v1/flat-link-proposals/confirm')).toEqual({
      items: [{ memberId: 'm1', memberVersion: 1, flatId: 'f1', relation: 'OWNER', household: 'OWNER' }],
    });
    expect(await screen.findByText('1 linked.')).toBeTruthy();
  });

  it('says when everybody is linked', async () => {
    const s = setup(manager, {}, { 'GET /api/v1/flat-link-proposals': () => json(page([])) });
    await renderApp(<LinkResidentsScreen />, { fetch: s.fetch });
    expect(await screen.findByTestId('link-empty')).toBeTruthy();
  });
});

describe('the phone menu (AC-9.5, F-003 Q10)', () => {
  it('shows My flat only to somebody with a current flat, and Link residents to the manager', async () => {
    await renderApp(<HomeScreen />, { fetch: setup(RESIDENT, {}).fetch });
    expect(await screen.findByTestId('menu-my-flat')).toBeTruthy();
    expect(screen.queryByTestId('menu-flats-link-residents')).toBeNull();
  });

  it('shows no My flat without a flat and no import on the phone', async () => {
    await renderApp(<HomeScreen />, { fetch: setup({ ...RESIDENT, flatLabels: [] }, {}).fetch });
    await screen.findByTestId('greeting');
    expect(screen.queryByTestId('menu-my-flat')).toBeNull();
    expect(screen.queryByTestId('menu-flats-import')).toBeNull();
  });
});
