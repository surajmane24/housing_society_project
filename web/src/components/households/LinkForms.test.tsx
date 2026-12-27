import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp, router } from '@/test/renderApp';
import { LinkFormScreen } from './LinkForms';

const ID = '00000000-0000-4000-8000-000000000201';
const TENANCY = '00000000-0000-4000-8000-000000000501';
const MANAGER = { ...ME, permissions: ['PROFILE_OWN', 'FLATS_VIEW', 'RESIDENTS_MANAGE', 'PEOPLE_VIEW'] };
const flat = (extra: Record<string, unknown> = {}) => ({
  id: ID,
  label: 'A-302',
  wing: { id: 'w', code: 'A' },
  ownerHousehold: { members: [] },
  version: 4,
  ...extra,
});
const tenantHousehold = {
  tenancyId: TENANCY,
  movedInOn: '2024-02-01',
  agreementExpired: false,
  policeVerification: 'NOT_RECORDED',
  version: 3,
  members: [],
};
const setup = (f: unknown, routes: Record<string, (r: Request) => Response> = {}) =>
  fakeServer({ 'GET /api/v1/me': () => json(MANAGER), [`GET /api/v1/flats/${ID}`]: () => json(f), ...routes });
const link = {
  linkId: 'l1',
  memberId: 'm1',
  name: 'New Owner',
  maskedMobile: '+91 ******3210',
  relation: 'OWNER',
  household: 'OWNER',
  primary: true,
  memberStatus: 'INVITED',
  addedOn: '2026-12-13',
  version: 0,
};

async function pickNew(user: ReturnType<typeof userEvent.setup>, name: string, mobile: string, prefix: string) {
  await user.click(await screen.findByRole('button', { name: 'Add a new person' }));
  await user.type(screen.getByLabelText('Name', { selector: `#${prefix}-name` }), name);
  await user.type(screen.getByLabelText('Mobile number', { selector: `#${prefix}-mobile` }), mobile);
  await user.type(screen.getByLabelText('E-mail address', { selector: `#${prefix}-email` }), 'new@example.in');
}

describe('household forms (S-14, S-15)', () => {
  it('adds an owner who is new: sends name, normalised number, date and the flat version, then offers the invitation text', async () => {
    const s = setup(flat(), {
      [`POST /api/v1/flats/${ID}/owners`]: () => json({ flat: flat(), invited: true, link }, 201),
    });
    const user = userEvent.setup();
    renderApp(<LinkFormScreen flatId={ID} kind="owner" />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'Save' }));
    expect(
      await screen.findByText('Choose a person from the list, or enter a name, a mobile number and an e-mail address'),
    ).toBeInTheDocument();
    expect(s.count(`POST /api/v1/flats/${ID}/owners`)).toBe(0);
    await pickNew(user, 'New Owner', '98765 43210', 'owner-person');
    await user.type(screen.getByLabelText('Owner since'), '2020-05-01');
    await user.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('New Owner is invited')).toBeInTheDocument();
    expect(s.calls.find((c) => c.key.endsWith('/owners'))!.body).toEqual({
      person: { name: 'New Owner', mobile: '+919876543210', email: 'new@example.in' },
      ownerSince: '2020-05-01',
      flatVersion: 4,
    });
    expect(screen.getByTestId('invite-text')).toHaveTextContent('You are invited to Green Meadows Society on HSP.');
  });

  it('finds a person who is in HSP already and sends only his id; a deactivated one needs the box', async () => {
    const people = {
      items: [
        {
          id: 'm9',
          name: 'Old Hand',
          maskedMobile: '+91 ******1111',
          roles: ['OWNER'],
          status: 'DEACTIVATED',
          invitedAt: '2026-01-01T00:00:00Z',
        },
      ],
      page: 0,
      size: 5,
      totalItems: 1,
    };
    const s = setup(flat(), {
      'GET /api/v1/people': () => json(people),
      [`POST /api/v1/flats/${ID}/owners`]: () => json({ flat: flat(), invited: false, link }, 201),
    });
    const user = userEvent.setup();
    renderApp(<LinkFormScreen flatId={ID} kind="owner" />, { fetch: s.fetch });
    await user.type(await screen.findByLabelText('Search a person in HSP'), 'old');
    await user.click(await screen.findByRole('button', { name: /Old Hand/ }));
    expect(screen.getByTestId('owner-person-chosen')).toHaveTextContent('Chosen: Old Hand');
    await user.click(screen.getByLabelText('This person was deactivated. Give access back.'));
    await user.type(screen.getByLabelText('Owner since'), '2020-05-01');
    await user.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(`/flats/${ID}`));
    expect(s.calls.find((c) => c.key.endsWith('/owners'))!.body).toEqual({
      person: { memberId: 'm9', reactivate: true },
      ownerSince: '2020-05-01',
      flatVersion: 4,
    });
  });

  it('shows the server text when the flat changed meanwhile and offers a reload', async () => {
    const s = setup(flat(), { [`POST /api/v1/flats/${ID}/owners`]: () => problem(409, 'CONCURRENT_MODIFICATION') });
    const user = userEvent.setup();
    renderApp(<LinkFormScreen flatId={ID} kind="owner" />, { fetch: s.fetch });
    await pickNew(user, 'New Owner', '9876543210', 'owner-person');
    await user.type(screen.getByLabelText('Owner since'), '2020-05-01');
    await user.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByRole('button', { name: 'Reload' })).toBeInTheDocument();
  });

  it('adds tenants with agreement and police verification; "done" needs the date of the verification', async () => {
    const s = setup(flat(), { [`POST /api/v1/flats/${ID}/tenancy`]: () => json(flat({ tenantHousehold }), 201) });
    const user = userEvent.setup();
    renderApp(<LinkFormScreen flatId={ID} kind="tenancy" />, { fetch: s.fetch });
    await pickNew(user, 'Nisha Iyer', '9123456780', 'tenant-person');
    await user.type(screen.getByLabelText('Move-in date'), '2024-02-01');
    await user.type(screen.getByLabelText('Agreement start'), '2024-02-01');
    await user.type(screen.getByLabelText('Agreement end'), '2025-01-31');
    await user.selectOptions(screen.getByLabelText('Police verification'), 'Done');
    await user.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('This field is required')).toBeInTheDocument();
    await user.type(screen.getByLabelText('Verified on'), '2024-02-10');
    await user.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(`/flats/${ID}`));
    expect(s.calls.find((c) => c.key.endsWith('/tenancy'))!.body).toEqual({
      tenants: [{ name: 'Nisha Iyer', mobile: '+919123456780', email: 'new@example.in' }],
      movedInOn: '2024-02-01',
      flatVersion: 4,
      agreementStart: '2024-02-01',
      agreementEnd: '2025-01-31',
      policeVerification: 'DONE',
      policeVerifiedOn: '2024-02-10',
    });
  });

  it('adds a co-tenant to the tenancy with its version, and a family member with the relation', async () => {
    const s = setup(flat({ tenantHousehold }), {
      [`POST /api/v1/flats/${ID}/tenancy/${TENANCY}/tenants`]: () => json({ flat: flat(), invited: false, link }, 201),
      [`POST /api/v1/flats/${ID}/family`]: () => json({ flat: flat(), invited: false, link }, 201),
    });
    const user = userEvent.setup();
    const first = renderApp(<LinkFormScreen flatId={ID} kind="coTenant" />, { fetch: s.fetch });
    await pickNew(user, 'Co Tenant', '9123456781', 'cotenant-person');
    await user.type(screen.getByLabelText('Move-in date'), '2024-03-01');
    await user.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(s.count(`POST /api/v1/flats/${ID}/tenancy/${TENANCY}/tenants`)).toBe(1));
    expect(s.calls.find((c) => c.key.endsWith('/tenants'))!.body).toMatchObject({
      movedInOn: '2024-03-01',
      version: 3,
    });
    first.unmount();
    renderApp(<LinkFormScreen flatId={ID} kind="family" />, { fetch: s.fetch });
    await pickNew(user, 'Kiran Rao', '9123456782', 'family-person');
    await user.selectOptions(screen.getByLabelText('Household'), 'Tenant household');
    await user.selectOptions(screen.getByLabelText('Relation'), 'Daughter');
    await user.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(s.count(`POST /api/v1/flats/${ID}/family`)).toBe(1));
    expect(s.calls.find((c) => c.key.endsWith('/family'))!.body).toEqual({
      person: { name: 'Kiran Rao', mobile: '+919123456782', email: 'new@example.in' },
      household: 'TENANT',
      familyRelation: 'DAUGHTER',
    });
  });

  it('asks the end preview again with the chosen existing new owner, so he is not shown as losing access (F-003/BUG-5)', async () => {
    const people = {
      items: [
        {
          id: 'm9',
          name: 'Old Hand',
          maskedMobile: '+91 ******1111',
          roles: ['FAMILY_MEMBER'],
          status: 'ACTIVE',
          invitedAt: '2026-01-01T00:00:00Z',
        },
      ],
      page: 0,
      size: 5,
      totalItems: 1,
    };
    const s = setup(flat({ ownerHousehold: { members: [link] } }), {
      'GET /api/v1/people': () => json(people),
      [`POST /api/v1/flats/${ID}/end-preview`]: () => json({ endingLinks: [link], losingAccess: [] }),
    });
    const user = userEvent.setup();
    renderApp(<LinkFormScreen flatId={ID} kind="transfer" />, { fetch: s.fetch });
    await user.type(await screen.findByLabelText('Search a person in HSP'), 'old');
    await user.click(await screen.findByRole('button', { name: /Old Hand/ }));
    await waitFor(() =>
      expect(s.calls.filter((c) => c.key.endsWith('/end-preview')).map((c) => c.body)).toContainEqual({
        scope: 'OWNER_HOUSEHOLD',
        newOwnerIds: ['m9'],
      }),
    );
  });

  it('transfers the flat to new owners after showing who loses access, and removes a second owner slot again', async () => {
    const s = setup(flat({ ownerHousehold: { members: [link] } }), {
      [`POST /api/v1/flats/${ID}/end-preview`]: () =>
        json({ endingLinks: [link], losingAccess: [{ memberId: 'm1', name: 'New Owner' }] }),
      [`POST /api/v1/flats/${ID}/transfer`]: () => json(flat()),
    });
    const user = userEvent.setup();
    renderApp(<LinkFormScreen flatId={ID} kind="transfer" />, { fetch: s.fetch });
    expect(await screen.findByTestId('access-loss')).toHaveTextContent('New Owner');
    await user.type(screen.getByLabelText('Date of transfer'), '2026-12-01');
    await user.click(screen.getByRole('button', { name: 'Add another owner' }));
    expect(screen.getAllByRole('button', { name: 'Remove' })).toHaveLength(2);
    await user.click(screen.getAllByRole('button', { name: 'Remove' })[1]!);
    await pickNew(user, 'Buyer One', '9123456783', 'new-owner-0');
    await user.click(screen.getByRole('button', { name: 'Confirm' }));
    await waitFor(() => expect(router.push).toHaveBeenCalledWith(`/flats/${ID}`));
    expect(s.calls.find((c) => c.key.endsWith('/transfer'))!.body).toEqual({
      date: '2026-12-01',
      newOwners: [{ name: 'Buyer One', mobile: '+919123456783', email: 'new@example.in' }],
      flatVersion: 4,
    });
  });

  it('lets the tenants move out with a date and the version of the tenancy', async () => {
    const s = setup(flat({ tenantHousehold }), {
      [`POST /api/v1/flats/${ID}/end-preview`]: () => json({ endingLinks: [], losingAccess: [] }),
      [`POST /api/v1/flats/${ID}/tenancy/${TENANCY}/move-out`]: () => json(flat()),
    });
    const user = userEvent.setup();
    renderApp(<LinkFormScreen flatId={ID} kind="moveOut" />, { fetch: s.fetch });
    expect(await screen.findByText('Nobody loses access.')).toBeInTheDocument();
    await user.type(screen.getByLabelText('Move-out date'), '2026-12-10');
    await user.click(screen.getByRole('button', { name: 'Confirm' }));
    await waitFor(() => expect(s.count(`POST /api/v1/flats/${ID}/tenancy/${TENANCY}/move-out`)).toBe(1));
    expect(s.calls.find((c) => c.key.endsWith('/move-out'))!.body).toEqual({ date: '2026-12-10', version: 3 });
  });
});
