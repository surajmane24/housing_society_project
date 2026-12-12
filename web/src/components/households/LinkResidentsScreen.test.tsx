import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { LinkResidentsScreen } from './LinkResidentsScreen';

const MANAGER = { ...ME, permissions: ['PROFILE_OWN', 'FLATS_VIEW', 'RESIDENTS_MANAGE'] };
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
const setup = (items: unknown[], routes: Record<string, (r: Request) => Response> = {}) =>
  fakeServer({
    'GET /api/v1/me': () => json(MANAGER),
    'GET /api/v1/flat-link-proposals': () => json(page(items)),
    ...routes,
  });

describe('link residents to flats (S-16, US-10)', () => {
  it('shows the proposed flat, "Not linked" with the old text when none matches, and the role that is dropped', async () => {
    const s = setup([
      proposal(1),
      proposal(2, { proposedFlat: undefined, matchCount: 0, legacyFlatLabel: 'Zeta 9' }),
      proposal(3, { proposedFlat: undefined, matchCount: 2 }),
      proposal(4, { roles: ['OWNER', 'TENANT'], droppedRoles: ['TENANT'] }),
    ]);
    renderApp(<LinkResidentsScreen />, { fetch: s.fetch });
    const one = await screen.findByTestId('proposal-m1');
    expect(within(one).getByTestId('proposed-flat')).toHaveTextContent('A-301');
    const two = screen.getByTestId('proposal-m2');
    expect(two).toHaveTextContent('Not linked: Zeta 9');
    expect(two).toHaveTextContent('No flat matches "Zeta 9". Choose the flat.');
    expect(within(two).getByRole('button', { name: 'Confirm Person 2' })).toBeDisabled();
    expect(screen.getByTestId('proposal-m3')).toHaveTextContent('2 flats match');
    expect(screen.getByTestId('proposal-m4')).toHaveTextContent('The role Tenant is not kept');
  });

  it('confirms one person with his version, and all of the page with a flat in one call', async () => {
    const s = setup([proposal(1), proposal(2), proposal(3, { proposedFlat: undefined, matchCount: 0 })], {
      'POST /api/v1/flat-link-proposals/confirm': () => json({ linked: 1 }),
    });
    const user = userEvent.setup();
    renderApp(<LinkResidentsScreen />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'Confirm Person 1' }));
    await waitFor(() => expect(s.count('POST /api/v1/flat-link-proposals/confirm')).toBe(1));
    expect(s.calls.find((c) => c.key.endsWith('/confirm'))!.body).toEqual({
      items: [{ memberId: 'm1', memberVersion: 1, flatId: 'f1', relation: 'OWNER', household: 'OWNER' }],
    });
    expect(await screen.findByText('1 linked.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Confirm all with a flat on this page' }));
    await waitFor(() => expect(s.count('POST /api/v1/flat-link-proposals/confirm')).toBe(2));
    const items = (s.calls.filter((c) => c.key.endsWith('/confirm'))[1]!.body as { items: { memberId: string }[] })
      .items;
    expect(items.map((i) => i.memberId)).toEqual(['m1', 'm2']);
  });

  it('chooses the flat by hand when nothing matched', async () => {
    const s = setup([proposal(3, { proposedFlat: undefined, matchCount: 0 })], {
      'GET /api/v1/flats': () => json({ items: [{ id: 'f9', label: 'B-101' }], page: 0, size: 5, totalItems: 1 }),
      'POST /api/v1/flat-link-proposals/confirm': () => json({ linked: 1 }),
    });
    const user = userEvent.setup();
    renderApp(<LinkResidentsScreen />, { fetch: s.fetch });
    await user.type(await screen.findByLabelText('Search a flat'), 'b-1');
    await user.click(await screen.findByRole('button', { name: 'B-101' }));
    await user.click(screen.getByRole('button', { name: 'Confirm Person 3' }));
    await waitFor(() => expect(s.count('POST /api/v1/flat-link-proposals/confirm')).toBe(1));
    expect(s.calls.find((c) => c.key.endsWith('/confirm'))!.body).toEqual({
      items: [{ memberId: 'm3', memberVersion: 3, flatId: 'f9', relation: 'OWNER', household: 'OWNER' }],
    });
  });

  it('says when everybody is linked, and shows the stale message with a reload when a person changed', async () => {
    renderApp(<LinkResidentsScreen />, { fetch: setup([]).fetch });
    expect(await screen.findByTestId('link-empty')).toHaveTextContent('Everybody is linked to a flat.');
    const s = setup([proposal(1)], {
      'POST /api/v1/flat-link-proposals/confirm': () => problem(409, 'CONCURRENT_MODIFICATION'),
    });
    const user = userEvent.setup();
    renderApp(<LinkResidentsScreen />, { fetch: s.fetch });
    await user.click(await screen.findByRole('button', { name: 'Confirm Person 1' }));
    expect(await screen.findByRole('button', { name: 'Reload' })).toBeInTheDocument();
  });
});
