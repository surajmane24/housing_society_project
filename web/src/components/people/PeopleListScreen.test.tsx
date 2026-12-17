import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { PeopleListScreen } from './PeopleListScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'PEOPLE_VIEW', 'PEOPLE_INVITE'] };
const row = (n: number, extra: Record<string, unknown> = {}) => ({
  id: `00000000-0000-4000-8000-0000000001${String(n).padStart(2, '0')}`,
  name: `Person ${n}`,
  maskedMobile: `+91 ******12${String(n).padStart(2, '0')}`,
  flatLabels: [`A-${n}`],
  roles: ['OWNER'],
  status: 'ACTIVE',
  invitedAt: '2026-12-01T05:00:00Z',
  invitedByName: 'Asha Patil',
  ...extra,
});
const page = (items: unknown[], extra: Record<string, unknown> = {}) => ({
  items,
  page: 0,
  size: 20,
  totalItems: items.length,
  ...extra,
});
const queryOf = (request: Request) => Object.fromEntries(new URL(request.url).searchParams.entries());

function server(handler: (request: Request) => Response | Promise<Response>, me = admin) {
  return fakeServer({ 'GET /api/v1/me': () => json(me), 'GET /api/v1/people': handler });
}
const lastQuery = (s: ReturnType<typeof server>) =>
  queryOf(
    vi
      .mocked(s.fetch)
      .mock.calls.filter(([r]) => new URL((r as Request).url).pathname === '/api/v1/people')
      .at(-1)![0] as Request,
  );

describe('people list (AC-6.1)', () => {
  it('shows name, masked number, flat, roles, status and the inviter, with a link to the person', async () => {
    const s = server(() => json(page([row(1), row(2, { status: 'INVITE_EXPIRED', roles: ['TENANT', 'OWNER'] })])));
    renderApp(<PeopleListScreen />, { fetch: s.fetch });
    const link = await screen.findByRole('link', { name: 'Open Person 1' });
    expect(link).toHaveAttribute('href', '/people/00000000-0000-4000-8000-000000000101');
    const rows = screen.getAllByRole('row');
    expect(within(rows[1]!).getAllByText('+91 ******1201').length).toBeGreaterThan(0); // the column and its copy for phones (BUG-7)
    expect(within(rows[1]!).getByText('A-1')).toBeInTheDocument();
    expect(within(rows[1]!).getByText('by Asha Patil')).toBeInTheDocument();
    expect(within(rows[2]!).getByText('Invite expired')).toBeInTheDocument();
    expect(within(rows[2]!).getAllByText('Tenant, Owner').length).toBeGreaterThan(0);
    expect(screen.getByTestId('list-count')).toHaveTextContent('2 entries');
    expect(lastQuery(s)).toEqual({ size: '20', sort: 'name,asc' });
  });

  it('shows the current flats, "Not linked: <old text>" for people who are not linked, and filters "Not linked to a flat" (F-003 AC-10.3, 10.5)', async () => {
    const s = server(() =>
      json(
        page([
          row(1, { flatLabels: ['A-1', 'B-2'] }),
          row(2, { flatLabels: [], legacyFlatLabel: 'Z 9' }),
          row(3, { flatLabels: [], roles: ['TENANT'] }),
        ]),
      ),
    );
    const user = userEvent.setup();
    renderApp(<PeopleListScreen />, { fetch: s.fetch });
    const rows = await screen.findAllByRole('row');
    expect(within(rows[1]!).getByText('A-1, B-2')).toBeInTheDocument();
    expect(within(rows[2]!).getByText('Not linked: Z 9')).toBeInTheDocument();
    expect(within(rows[3]!).getByText('Not linked')).toBeInTheDocument();
    await user.selectOptions(screen.getByLabelText('Flat link'), 'Not linked to a flat');
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ linked: 'false' }));
  });

  it('offers "Invite person" only to somebody who may invite', async () => {
    const withInvite = server(() => json(page([row(1)])));
    const { unmount } = renderApp(<PeopleListScreen />, { fetch: withInvite.fetch });
    expect(await screen.findByRole('link', { name: 'Invite person' })).toHaveAttribute('href', '/people/invite');
    unmount();
    const viewOnly = server(() => json(page([row(1)])), {
      ...ME,
      permissions: ['PROFILE_OWN', 'SESSION_OWN', 'PEOPLE_VIEW'],
    });
    renderApp(<PeopleListScreen />, { fetch: viewOnly.fetch });
    await screen.findByRole('link', { name: 'Open Person 1' });
    expect(screen.queryByRole('link', { name: 'Invite person' })).not.toBeInTheDocument();
  });

  it('asks the server with the search text (after a short pause), the role and the status, from the first page', async () => {
    const s = server(() => json(page([row(1)])));
    const user = userEvent.setup();
    renderApp(<PeopleListScreen />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Open Person 1' });
    await user.type(screen.getByLabelText('Search by name or mobile number'), 'meera');
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ search: 'meera' }));
    await user.selectOptions(screen.getByLabelText('Role'), 'TREASURER');
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ search: 'meera', role: 'TREASURER' }));
    await user.selectOptions(screen.getByLabelText('Status'), 'INVITE_EXPIRED');
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ role: 'TREASURER', status: 'INVITE_EXPIRED' }));
    expect(lastQuery(s)).not.toHaveProperty('page');
  });

  it('sorts by a header and turns the direction on a second click', async () => {
    const s = server(() => json(page([row(1)])));
    const user = userEvent.setup();
    renderApp(<PeopleListScreen />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Open Person 1' });
    await user.click(screen.getByRole('button', { name: 'Sort by Name' }));
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ sort: 'name,desc' }));
    await user.click(screen.getByRole('button', { name: 'Sort by Invited' }));
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ sort: 'invitedAt,asc' }));
    expect(screen.getByRole('columnheader', { name: /Invited/ })).toHaveAttribute('aria-sort', 'ascending');
    expect(screen.queryByRole('button', { name: 'Sort by Flat' })).not.toBeInTheDocument();
  });

  it('pages with Previous and Next', async () => {
    const s = server((r) => {
      const p = Number(queryOf(r).page ?? 0);
      return json(page([row(p + 1)], { page: p, totalItems: 45 }));
    });
    const user = userEvent.setup();
    renderApp(<PeopleListScreen />, { fetch: s.fetch });
    await screen.findByRole('link', { name: 'Open Person 1' });
    expect(screen.getByText('Page 1 of 3')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled();
    await user.click(screen.getByRole('button', { name: 'Next' }));
    expect(await screen.findByRole('link', { name: 'Open Person 2' })).toBeInTheDocument();
    expect(lastQuery(s)).toMatchObject({ page: '1' });
    expect(screen.getByText('Page 2 of 3')).toBeInTheDocument();
  });

  it('says so when there is nobody, and when no one matches the filters (with a way back)', async () => {
    const s = server((r) => json(page(queryOf(r).role ? [] : [])));
    const user = userEvent.setup();
    renderApp(<PeopleListScreen />, { fetch: s.fetch });
    expect(await screen.findByText('No people yet. Invite the first person.')).toBeInTheDocument();
    await user.selectOptions(screen.getByLabelText('Role'), 'OWNER');
    expect(await screen.findByText('No person matches these filters.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Clear filters' }));
    expect(await screen.findByText('No people yet. Invite the first person.')).toBeInTheDocument();
    expect(screen.getByLabelText('Role')).toHaveValue('');
  });

  it('shows an error with "Try again" when the list cannot be loaded', async () => {
    let fail = true;
    const s = server(() => (fail ? problem(500, 'INTERNAL_ERROR') : json(page([row(1)]))));
    const user = userEvent.setup();
    renderApp(<PeopleListScreen />, { fetch: s.fetch });
    // a server error is asked again twice (0.5 s and 1 s) before the list gives up
    expect(await screen.findByText('The list could not be loaded.', {}, { timeout: 5000 })).toBeInTheDocument();
    fail = false;
    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('link', { name: 'Open Person 1' })).toBeInTheDocument();
  });
});
