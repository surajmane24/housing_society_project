import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { fakeServer, json, ME, problem } from '@/test/server';
import { renderApp } from '@/test/renderApp';
import { PeopleScreen } from './PeopleScreen';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));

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
function server(handler: (request: Request) => Response | Promise<Response>, me: object = admin) {
  return fakeServer({ 'GET /api/v1/me': () => json(me), 'GET /api/v1/people': handler });
}
const lastQuery = (s: ReturnType<typeof server>) => {
  const calls = (s.fetch as unknown as jest.Mock).mock.calls as [Request][];
  return queryOf(calls.filter(([r]) => new URL(r.url).pathname === '/api/v1/people').at(-1)![0]);
};

beforeEach(() => mockPush.mockClear());

describe('long names on the phone (BUG-6)', () => {
  it('a name of 100 characters without a space can shrink and wrap inside the row, and the status stays', async () => {
    const longName = 'Subramaniam'.repeat(9) + 'X';
    const s = server(() => json(page([row(1, { name: longName })])));
    await renderApp(<PeopleScreen />, { fetch: s.fetch });
    const name = await screen.findByText(longName, {}, { timeout: 8000 }); // the first render of a file is slow when all suites run at once
    expect(name.props.style).toEqual(expect.objectContaining({ flexShrink: 1, minWidth: 0 }));
    expect(screen.getByTestId('person-status')).toBeTruthy();
  });
});

describe('people list on the phone (AC-6.1, 3.2)', () => {
  it('says "You do not have access" to a resident and asks the server for nothing', async () => {
    const s = server(() => json(page([])), { ...ME, roles: ['OWNER'], permissions: ['PROFILE_OWN', 'SESSION_OWN'] });
    await renderApp(<PeopleScreen />, { fetch: s.fetch });
    expect((await screen.findByTestId('forbidden')).props.children).toBe('You do not have access');
    expect(s.count('GET /api/v1/people')).toBe(0);
  });

  it('shows name, masked number, flat, roles, status and the inviter; a tap opens the person', async () => {
    const s = server(() => json(page([row(1), row(2, { status: 'INVITE_EXPIRED', roles: ['TENANT', 'OWNER'] })])));
    await renderApp(<PeopleScreen />, { fetch: s.fetch });
    await screen.findByText('Person 1');
    expect(screen.getByText('+91 ******1201')).toBeTruthy();
    expect(screen.getByText('A-2 · Tenant, Owner')).toBeTruthy();
    expect(screen.getAllByTestId('person-status').map((n) => n.props.children)).toEqual(['Active', 'Invite expired']);
    expect(screen.getAllByText('01-Dec-2026 · by Asha Patil')).toHaveLength(2);
    expect(screen.getByTestId('list-count').props.children).toBe('2 entries');
    expect(lastQuery(s)).toEqual({ size: '20', sort: 'name,asc' });
    await fireEvent.press(screen.getByLabelText('Open Person 1'));
    expect(mockPush).toHaveBeenCalledWith('/people/00000000-0000-4000-8000-000000000101');
  });

  it('a list that is refused by a limit says how long to wait (B-131)', async () => {
    const s = server(() => problem(429, 'RATE_LIMITED', { limit: 'reads', retryAfterSeconds: 120 }));
    await renderApp(<PeopleScreen />, { fetch: s.fetch });
    expect(await screen.findByText('Too many requests. Please try again in 2 minutes.')).toBeTruthy();
    expect(screen.getByTestId('list-retry')).toBeTruthy();
  });

  it('offers "Invite person" only to somebody who may invite', async () => {
    const s = server(() => json(page([row(1)])));
    const first = await renderApp(<PeopleScreen />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('invite-person'));
    expect(mockPush).toHaveBeenCalledWith('/people/invite');
    await first.unmount();
    const viewOnly = server(() => json(page([row(1)])), {
      ...ME,
      permissions: ['PROFILE_OWN', 'SESSION_OWN', 'PEOPLE_VIEW'],
    });
    await renderApp(<PeopleScreen />, { fetch: viewOnly.fetch });
    await screen.findByText('Person 1');
    expect(screen.queryByTestId('invite-person')).toBeNull();
  });

  it('asks the server with the search text (after a pause), the role and the status, from the first page', async () => {
    const s = server(() => json(page([row(1)])));
    await renderApp(<PeopleScreen />, { fetch: s.fetch });
    await screen.findByText('Person 1');
    await fireEvent.changeText(screen.getByTestId('search'), 'meera');
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ search: 'meera' }));
    await fireEvent.press(screen.getByTestId('filter-role-TREASURER'));
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ search: 'meera', role: 'TREASURER' }));
    await fireEvent.press(screen.getByTestId('filter-status-INVITE_EXPIRED'));
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ role: 'TREASURER', status: 'INVITE_EXPIRED' }));
    expect(lastQuery(s)).not.toHaveProperty('page');
  });

  it('sorts and turns the direction on a second tap', async () => {
    const s = server(() => json(page([row(1)])));
    await renderApp(<PeopleScreen />, { fetch: s.fetch });
    await screen.findByText('Person 1');
    await fireEvent.press(screen.getByTestId('sort-name'));
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ sort: 'name,desc' }));
    await fireEvent.press(screen.getByTestId('sort-invitedAt'));
    await waitFor(() => expect(lastQuery(s)).toMatchObject({ sort: 'invitedAt,asc' }));
  });

  it('pages with Previous and Next', async () => {
    const s = server((r) => {
      const p = Number(queryOf(r).page ?? 0);
      return json(page([row(p + 1)], { page: p, totalItems: 45 }));
    });
    await renderApp(<PeopleScreen />, { fetch: s.fetch });
    await screen.findByText('Person 1');
    expect(screen.getByText('Page 1 of 3')).toBeTruthy();
    expect(screen.getByTestId('page-previous').props.accessibilityState.disabled).toBe(true);
    await fireEvent.press(screen.getByTestId('page-next'));
    await screen.findByText('Person 2');
    expect(lastQuery(s)).toMatchObject({ page: '1' });
    expect(screen.getByText('Page 2 of 3')).toBeTruthy();
  });

  it('says so when there is nobody and when nobody matches, with a way back', async () => {
    const s = server(() => json(page([])));
    await renderApp(<PeopleScreen />, { fetch: s.fetch });
    expect(await screen.findByText('No people yet. Invite the first person.')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('filter-role-OWNER'));
    expect(await screen.findByText('No person matches these filters.')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('list-clear'));
    expect(await screen.findByText('No people yet. Invite the first person.')).toBeTruthy();
  });

  it('shows an error with "Try again" when the list cannot be loaded', async () => {
    let fail = true;
    const s = server(() => (fail ? problem(500, 'INTERNAL_ERROR') : json(page([row(1)]))));
    await renderApp(<PeopleScreen />, { fetch: s.fetch });
    expect(await screen.findByText('The list could not be loaded.')).toBeTruthy();
    fail = false;
    await fireEvent.press(screen.getByTestId('list-retry'));
    expect(await screen.findByText('Person 1')).toBeTruthy();
  });
});
