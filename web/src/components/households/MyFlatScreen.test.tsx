import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { MyFlatScreen } from './MyFlatScreen';

const FLAT = '00000000-0000-4000-8000-000000000201';
const RESIDENT = { ...ME, roles: ['OWNER'], flatLabels: ['A-302'], permissions: ['PROFILE_OWN', 'MY_FLAT'] };
const member = (n: number, extra: Record<string, unknown> = {}) => ({
  linkId: `l${n}`,
  memberId: `m${n}`,
  name: n === 1 ? 'Asha Patil' : `Family ${n}`,
  maskedMobile: `+91 ******000${n}`,
  mobile: `+9190000000${n}0`,
  relation: n === 1 ? 'OWNER' : 'FAMILY',
  familyRelation: n === 1 ? undefined : 'SON',
  household: 'OWNER',
  primary: n === 1,
  memberStatus: 'ACTIVE',
  addedOn: '2026-12-01',
  movedInOn: '2024-01-01',
  version: n,
  ...extra,
});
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
  household: [member(1), member(2)],
  primaryOwnerName: 'Asha Patil',
  primaryOwnerMaskedMobile: '+91 ******0001',
  primaryTenantName: 'Nisha Iyer',
  primaryTenantMaskedMobile: '+91 ******6780',
  ...extra,
});
const setup = (flats: unknown[], routes: Record<string, (r: Request) => Response> = {}) =>
  fakeServer({ 'GET /api/v1/me': () => json(RESIDENT), 'GET /api/v1/my-flats': () => json(flats), ...routes });

describe('my flat (S-18, US-9)', () => {
  it('shows my household and, of the other household, only the masked number of its primary person', async () => {
    const s = setup([mine()]);
    renderApp(<MyFlatScreen />, { fetch: s.fetch });
    const card = await screen.findByTestId('my-flat-A-302');
    expect(card).toHaveTextContent('Flat A-302');
    expect(card).toHaveTextContent('You are owner of this flat');
    expect(within(card).getByText('Family 2')).toBeInTheDocument();
    const other = within(card).getByTestId('other-household');
    expect(other).toHaveTextContent('Tenant: Nisha Iyer +91 ******6780');
    expect(other).not.toHaveTextContent('Owner:');
  });

  it('shows the status of every person of my household (AC-9.1, F-003/BUG-10)', async () => {
    const s = setup([mine({ household: [member(1), member(2, { memberStatus: 'INVITED' })] })]);
    renderApp(<MyFlatScreen />, { fetch: s.fetch });
    const card = await screen.findByTestId('my-flat-A-302');
    const statuses = within(card)
      .getAllByTestId('person-status')
      .map((n) => n.textContent);
    expect(statuses).toEqual(['Active', 'Invited']);
  });

  it('a family member sees the household but has no buttons to add or remove', async () => {
    const s = setup([mine({ head: false, myRelation: 'FAMILY', household: [member(1), member(2)] })]);
    renderApp(<MyFlatScreen />, { fetch: s.fetch });
    await screen.findByTestId('my-flat-A-302');
    expect(screen.queryByRole('button', { name: 'Add family member' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Remove/ })).not.toBeInTheDocument();
  });

  it('says so when there is no flat', async () => {
    renderApp(<MyFlatScreen />, { fetch: setup([]).fetch });
    expect(await screen.findByText(/You have no flat yet/)).toBeInTheDocument();
  });

  it('the head adds a family member and gets the invitation text', async () => {
    const s = setup([mine()], {
      [`POST /api/v1/my-flats/${FLAT}/family`]: () => json({ flat: mine(), invited: true }, 201),
    });
    const user = userEvent.setup();
    renderApp(<MyFlatScreen />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'Add family member' }));
    await user.click(screen.getByRole('button', { name: 'Add' }));
    expect(await screen.findAllByText('This field is required')).not.toHaveLength(0);
    expect(s.count(`POST /api/v1/my-flats/${FLAT}/family`)).toBe(0);
    await user.type(screen.getByLabelText('Name'), 'Kiran Patil');
    await user.type(screen.getByLabelText('Mobile number'), '98765 43210');
    await user.type(screen.getByLabelText('E-mail address'), 'kiran@example.in');
    await user.selectOptions(screen.getByLabelText('Relation'), 'Spouse');
    await user.click(screen.getByRole('button', { name: 'Add' }));
    expect(await screen.findByTestId('my-flat-invited')).toHaveTextContent('Kiran Patil is added. Nothing was sent.');
    expect(s.calls.find((c) => c.key.endsWith('/family'))!.body).toEqual({
      name: 'Kiran Patil',
      mobile: '+919876543210',
      email: 'kiran@example.in',
      familyRelation: 'SPOUSE',
    });
  });

  it('a number that is in HSP already gets the neutral text, without any name (D-1)', async () => {
    const s = setup([mine()], { [`POST /api/v1/my-flats/${FLAT}/family`]: () => problem(409, 'MOBILE_NOT_AVAILABLE') });
    const user = userEvent.setup();
    renderApp(<MyFlatScreen />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'Add family member' }));
    await user.type(screen.getByLabelText('Name'), 'Kiran Patil');
    await user.type(screen.getByLabelText('Mobile number'), '9876543210');
    await user.type(screen.getByLabelText('E-mail address'), 'kiran@example.in');
    await user.selectOptions(screen.getByLabelText('Relation'), 'Son');
    await user.click(screen.getByRole('button', { name: 'Add' }));
    expect(
      await screen.findByText('This mobile number cannot be added here. Ask the Society Admin.'),
    ).toBeInTheDocument();
  });

  it('at the limit of a day it says how long to wait (F-025 AC-12.8)', async () => {
    const s = setup([mine()], {
      [`POST /api/v1/my-flats/${FLAT}/family`]: () =>
        problem(429, 'RATE_LIMITED', { limit: 'FAMILY_ADD', retryAfterSeconds: 7200 }),
    });
    const user = userEvent.setup();
    renderApp(<MyFlatScreen />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'Add family member' }));
    await user.type(screen.getByLabelText('Name'), 'Kiran Patil');
    await user.type(screen.getByLabelText('Mobile number'), '9876543210');
    await user.type(screen.getByLabelText('E-mail address'), 'kiran@example.in');
    await user.selectOptions(screen.getByLabelText('Relation'), 'Son');
    await user.click(screen.getByRole('button', { name: 'Add' }));
    expect(
      await screen.findByText('You tried to add family members too often today. Please try again in about 2 hours.'),
    ).toBeInTheDocument();
  });

  it('removes a family member with the last day and the version of his link', async () => {
    const s = setup([mine()], { [`POST /api/v1/my-flats/${FLAT}/family/l2/end`]: () => json(mine()) });
    const user = userEvent.setup();
    renderApp(<MyFlatScreen />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'Remove Family 2' }));
    await user.type(screen.getByLabelText('Last day'), '2026-12-10');
    await user.click(screen.getByRole('button', { name: /^Remove$/ }));
    await waitFor(() => expect(s.count(`POST /api/v1/my-flats/${FLAT}/family/l2/end`)).toBe(1));
    expect(s.calls.find((c) => c.key.endsWith('/end'))!.body).toEqual({ date: '2026-12-10', version: 2 });
  });
});
