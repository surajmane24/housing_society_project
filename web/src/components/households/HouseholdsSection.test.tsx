import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { FlatScreen } from '@/components/structure/FlatScreen';

const ID = '00000000-0000-4000-8000-000000000201';
const MANAGER = { ...ME, permissions: ['PROFILE_OWN', 'FLATS_VIEW', 'RESIDENTS_MANAGE', 'PEOPLE_VIEW_MOBILE'] };
const VIEWER = { ...ME, permissions: ['PROFILE_OWN', 'FLATS_VIEW'] };
const link = (n: number, extra: Record<string, unknown> = {}) => ({
  linkId: `00000000-0000-4000-8000-0000000003${String(n).padStart(2, '0')}`,
  memberId: `00000000-0000-4000-8000-0000000004${String(n).padStart(2, '0')}`,
  name: `Resident ${n}`,
  maskedMobile: `+91 ******12${String(n).padStart(2, '0')}`,
  relation: 'OWNER',
  household: 'OWNER',
  primary: false,
  memberStatus: 'ACTIVE',
  addedOn: '2026-12-01',
  movedInOn: '2020-01-05',
  version: 2,
  ...extra,
});
const flat = (extra: Record<string, unknown> = {}) => ({
  id: ID,
  label: 'A-302',
  wing: { id: 'w', code: 'A' },
  number: '302',
  floor: 3,
  type: 'TWO_BHK',
  use: 'RESIDENTIAL',
  area: '850.50',
  areaBasis: 'CARPET',
  ownerLivesHere: true,
  occupancy: 'RENTED',
  hasHistory: false,
  ownerHousehold: { members: [link(1, { primary: true }), link(2)] },
  version: 4,
  ...extra,
});
const tenant = {
  tenancyId: '00000000-0000-4000-8000-000000000501',
  movedInOn: '2024-02-01',
  agreementStart: '2024-02-01',
  agreementEnd: '2025-01-31',
  agreementExpired: true,
  policeVerification: 'DONE',
  policeVerifiedOn: '2024-02-10',
  version: 3,
  members: [
    link(3, {
      relation: 'TENANT',
      household: 'TENANT',
      primary: true,
      movedInOn: undefined,
      movedInBefore: '2026-12-12',
    }),
  ],
};
const setup = (me: unknown, f: unknown, routes: Record<string, (r: Request) => Response> = {}) =>
  fakeServer({ 'GET /api/v1/me': () => json(me), [`GET /api/v1/flats/${ID}`]: () => json(f), ...routes });

describe('households of a flat (S-13)', () => {
  it('lists the owners with primary, relation and number, and the tenants with agreement and verification', async () => {
    const s = setup(MANAGER, flat({ tenantHousehold: tenant }));
    renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    const owners = await screen.findByTestId('owner-household');
    expect(within(owners).getByText('Resident 1')).toBeInTheDocument();
    expect(within(owners).getByText('Primary')).toBeInTheDocument();
    expect(within(owners).getAllByText('+91 ******1201').length).toBe(1);
    expect(within(owners).getAllByText('05-Jan-2020').length).toBe(2);
    const tenants = screen.getByTestId('tenant-household');
    expect(within(tenants).getByText('before 12-Dec-2026')).toBeInTheDocument();
    expect(screen.getByTestId('tenancy-facts')).toHaveTextContent('01-Feb-2024 to 31-Jan-2025');
    expect(screen.getByTestId('tenancy-facts')).toHaveTextContent('Done · Verified on 10-Feb-2024');
    expect(within(tenants).getByText('Agreement expired')).toBeInTheDocument();
  });

  it('shows who added a family member and when (AC-7.8, F-003/BUG-9), and nothing for people the admin added', async () => {
    const added = link(5, {
      relation: 'FAMILY',
      familyRelation: 'SON',
      addedByName: 'Asha Patil',
      addedOn: '2026-12-11T07:00:00Z',
    });
    const s = setup(MANAGER, flat({ ownerHousehold: { members: [link(1, { primary: true }), added] } }));
    renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    const owners = await screen.findByTestId('owner-household');
    expect(within(owners).getByTestId('added-by')).toHaveTextContent('Added by Asha Patil on 11-Dec-2026');
    expect(within(owners).getAllByTestId('added-by')).toHaveLength(1);
  });

  it('offers the actions to somebody who manages residents, and nothing but the lists to a viewer', async () => {
    const manager = setup(MANAGER, flat());
    const { unmount } = renderApp(<FlatScreen id={ID} />, { fetch: manager.fetch });
    expect(await screen.findByRole('link', { name: 'Add owner' })).toHaveAttribute('href', `/flats/${ID}/owners/new`);
    expect(screen.getByRole('link', { name: 'Transfer flat' })).toHaveAttribute('href', `/flats/${ID}/transfer`);
    expect(screen.getByRole('link', { name: 'Add tenants' })).toHaveAttribute('href', `/flats/${ID}/tenancy/new`);
    expect(screen.queryByRole('link', { name: 'Tenants move out' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'End Resident 1' })).toBeInTheDocument();
    unmount();
    const viewer = setup(VIEWER, flat());
    renderApp(<FlatScreen id={ID} />, { fetch: viewer.fetch });
    await screen.findByTestId('owner-household');
    expect(screen.queryByRole('link', { name: 'Add owner' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'End Resident 1' })).not.toBeInTheDocument();
  });

  it('makes a person primary with the version of his link; the primary has no such button', async () => {
    const s = setup(MANAGER, flat(), {
      [`POST /api/v1/flats/${ID}/links/${link(2).linkId}/primary`]: () => json(flat()),
    });
    const user = userEvent.setup();
    renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    expect(screen.queryByRole('button', { name: 'Make primary Resident 1' })).not.toBeInTheDocument();
    await user.click(await screen.findByRole('button', { name: 'Make primary Resident 2' }));
    await waitFor(() => expect(s.count(`POST /api/v1/flats/${ID}/links/${link(2).linkId}/primary`)).toBe(1));
    expect(s.calls.find((c) => c.key.endsWith('/primary'))!.body).toEqual({ version: 2 });
  });

  it('ends a person after showing who loses access, with the date and the version (AC-8.x, US-10)', async () => {
    const s = setup(MANAGER, flat(), {
      [`POST /api/v1/flats/${ID}/end-preview`]: () =>
        json({ endingLinks: [link(2)], losingAccess: [{ memberId: link(2).memberId, name: 'Resident 2' }] }),
      [`POST /api/v1/flats/${ID}/links/${link(2).linkId}/end`]: () => json(flat()),
    });
    const user = userEvent.setup();
    renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'End Resident 2' }));
    const preview = await screen.findByTestId('access-loss');
    expect(preview).toHaveTextContent('These people lose access to HSP');
    expect(within(preview).getByText('Resident 2')).toBeInTheDocument();
    expect(s.calls.find((c) => c.key.endsWith('/end-preview'))!.body).toEqual({
      scope: 'LINK',
      linkId: link(2).linkId,
    });
    await user.click(screen.getByRole('button', { name: 'Confirm' }));
    expect(await screen.findByText('This field is required')).toBeInTheDocument();
    expect(s.count(`POST /api/v1/flats/${ID}/links/${link(2).linkId}/end`)).toBe(0);
    await user.type(screen.getByLabelText('Last day'), '2026-12-10');
    await user.click(screen.getByRole('button', { name: 'Confirm' }));
    await waitFor(() => expect(s.count(`POST /api/v1/flats/${ID}/links/${link(2).linkId}/end`)).toBe(1));
    expect(s.calls.find((c) => c.key.endsWith('/end'))!.body).toEqual({ date: '2026-12-10', version: 2 });
  });

  it('corrects dates and removes a link entered by mistake; a refused primary shows the server text', async () => {
    const s = setup(MANAGER, flat(), {
      [`PUT /api/v1/flats/${ID}/links/${link(1).linkId}/dates`]: () => json(flat()),
      [`DELETE /api/v1/flats/${ID}/links/${link(1).linkId}`]: () => problem(409, 'PRIMARY_MUST_CHANGE'),
    });
    const user = userEvent.setup();
    renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'Correct dates Resident 1' }));
    const since = screen.getByLabelText('Move-in date');
    expect(since).toHaveValue('2020-01-05');
    await user.clear(since);
    await user.type(since, '2019-06-01');
    await user.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(s.count(`PUT /api/v1/flats/${ID}/links/${link(1).linkId}/dates`)).toBe(1));
    expect(s.calls.find((c) => c.key.endsWith('/dates'))!.body).toEqual({ movedInOn: '2019-06-01', version: 2 });
    await user.click(screen.getByRole('button', { name: 'Remove (entered by mistake) Resident 1' }));
    await user.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Remove' }));
    await waitFor(() => expect(s.count(`DELETE /api/v1/flats/${ID}/links/${link(1).linkId}`)).toBe(1));
    expect(await screen.findByText(/primary/i, { selector: '[role="alert"]' })).toBeInTheDocument();
  });

  it('shows the past residents newest first and pages through them', async () => {
    const past = (n: number) => link(n, { movedOutOn: '2023-03-01', endReason: 'TRANSFER', movedInOn: '2010-01-01' });
    const s = setup(MANAGER, flat({ hasHistory: true }), {
      [`GET /api/v1/flats/${ID}/history`]: () => json({ items: [past(7), past(8)], page: 0, size: 1, totalItems: 2 }),
    });
    renderApp(<FlatScreen id={ID} />, { fetch: s.fetch });
    const history = await screen.findByTestId('flat-history');
    await within(history).findByText('Resident 7');
    expect(history).toHaveTextContent('01-Jan-2010 → 01-Mar-2023');
    expect(within(history).getAllByText('Sold or transferred').length).toBe(2);
    expect(within(history).getByRole('button', { name: 'Next' })).toBeEnabled();
  });
});
