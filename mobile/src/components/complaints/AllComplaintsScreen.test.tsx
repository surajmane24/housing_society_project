import { fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import type { ComponentProps } from 'react';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, problem } from '@/test/server';
import { AllComplaintsScreen } from './AllComplaintsScreen';
import { ALL, COMPLAINT_ID, handler, item, page, PEOPLE } from './complaintTestData';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));
beforeEach(() => mockPush.mockClear());

const LIST = `GET ${ALL}`;
const FIGURES = {
  open: 6,
  inProgress: 5,
  resolved: 4,
  pastTarget: 3,
  unassigned: 2,
  ratingAverage: 4.2,
  ratingCount: 38,
};
const row = (over: object = {}) => ({
  ...item(),
  raisedBy: PEOPLE.ravi,
  assignee: null,
  wasAssignedTo: null,
  solveBy: '2026-12-24T06:30:00Z',
  pastTarget: false,
  commentCount: 0,
  ratingStars: null,
  ...over,
});
async function open(
  routes: Record<string, () => Response> = {},
  props: ComponentProps<typeof AllComplaintsScreen> = {},
) {
  const s = fakeServer({
    'GET /api/v1/me': () => json(handler),
    [LIST]: () => json(page([row()])),
    [`GET ${ALL}/figures`]: () => json(FIGURES),
    ...routes,
  });
  await renderApp(<AllComplaintsScreen {...props} />, { fetch: s.fetch });
  return s;
}
/** The filters of every request for the list, without the page size. */
const asked = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === ALL)
    .map((u) => Object.fromEntries([...u.searchParams].filter(([name]) => name !== 'size')));
const last = (s: { fetch: unknown }, expected: object) =>
  waitFor(() => expect(asked(s).at(-1)).toEqual(expect.objectContaining(expected)));
const press = (id: string) => fireEvent.press(screen.getByTestId(id));

describe('all complaints on the phone (S-58; F-009 US-6)', () => {
  it('shows every fact of a complaint, marks as words, and opens it (AC-6.1)', async () => {
    await open({
      [LIST]: () =>
        json(
          page([
            row({ assignee: PEOPLE.vijay, pastTarget: true, commentCount: 12, title: 'Tap <b>x</b>' }),
            row({ id: 'c2', number: 1041, wasAssignedTo: 'Old Name', about: 'COMMON_AREA', place: 'Gate' }),
            row({ id: 'c3', number: 1040, title: null, status: 'CLOSED', closedHow: 'CONFIRMED', ratingStars: 4 }),
          ]),
        ),
    });
    const first = within(await screen.findByTestId(`complaint-${COMPLAINT_ID}`));
    for (const text of [
      'C-1042',
      'Tap <b>x</b>',
      'Open',
      'Water supply and plumbing · A-302',
      'Raised on: 20-Dec-2026, Ravi Shah',
      'Assigned to: Vijay Rao',
      'Solve by: 24-Dec-2026, 12:00 PM',
      'Past target',
      'Comments: 12',
    ])
      expect(first.getByText(text)).toBeTruthy();
    const second = within(screen.getByTestId('complaint-c2'));
    expect(second.getByText('Assigned to: Unassigned (was Old Name)')).toBeTruthy();
    expect(second.getByText('Water supply and plumbing · Common area (Gate)')).toBeTruthy();
    expect(second.queryByText('Past target')).toBeNull();
    const third = within(screen.getByTestId('complaint-c3'));
    for (const text of ['Title removed', 'Closed (confirmed by the resident)', /4 of 5 stars/])
      expect(third.getByText(text)).toBeTruthy();
    await press(`complaint-${COMPLAINT_ID}`);
    expect(mockPush).toHaveBeenCalledWith(`/complaints/${COMPLAINT_ID}`);
  });

  it('shows the numbers and the average; a press sets that filter and takes the others away (AC-6.4)', async () => {
    const s = await open();
    await waitFor(() => expect(screen.getByTestId('figure-open').props.children).toBe(6));
    expect(
      ['inProgress', 'resolved', 'pastTarget', 'unassigned'].map(
        (n) => screen.getByTestId(`figure-${n}`).props.children as number,
      ),
    ).toEqual([5, 4, 3, 2]);
    expect(screen.getByTestId('figure-rating').props.children).toBe(
      'Average rating of the last 90 days: 4.2 (38 ratings)',
    );
    for (const [name, filter] of [
      ['open', { status: 'OPEN' }],
      ['inProgress', { status: 'IN_PROGRESS' }],
      ['resolved', { status: 'RESOLVED' }],
      ['pastTarget', { pastTarget: 'true' }],
      ['unassigned', { assigned: 'NONE' }],
    ] as const) {
      await press(`choose-${name}`);
      await waitFor(() => expect(asked(s).at(-1)).toEqual(filter));
      expect(screen.getByTestId(`choose-${name}`).props.accessibilityState).toMatchObject({ selected: true });
    }
  });

  it('filters by status, me, unassigned and past target, and searches; the larger filters are on the web (AC-6.2, 6.3)', async () => {
    const s = await open();
    await screen.findByText('C-1042');
    expect(asked(s)).toEqual([{}]);
    await press('filter-status-CLOSED');
    await last(s, { status: 'CLOSED' });
    await press('filter-assigned-ME');
    await last(s, { status: 'CLOSED', assigned: 'ME' });
    await press('filter-assigned-NONE');
    await last(s, { assigned: 'NONE' });
    await press('filter-past-target-true');
    await last(s, { status: 'CLOSED', assigned: 'NONE', pastTarget: 'true' });
    await fireEvent.changeText(screen.getByTestId('search'), 'Ravi');
    await last(s, { q: 'Ravi' });
    for (const text of ['Category', 'About', 'Raised from', 'Rating']) expect(screen.queryByText(text)).toBeNull();
  });

  it('sorts by the raised time and by "Solve by" (AC-6.2)', async () => {
    const s = await open();
    await screen.findByText('C-1042');
    await press('sort-solveBy');
    await waitFor(() => expect(asked(s).at(-1)?.sort).toMatch(/^solveBy/));
    await press('sort-raisedAt');
    await waitFor(() => expect(asked(s).at(-1)?.sort).toMatch(/^raisedAt/));
  });

  it('from the weekly summary it opens with the late ones; the filter can be cleared (AC-13.11)', async () => {
    const s = await open({ [LIST]: () => json(page([])) }, { initial: { pastTarget: 'true' } });
    await screen.findByText('No complaint matches these filters.');
    expect(asked(s)).toEqual([{ pastTarget: 'true' }]);
    await press('list-clear');
    await waitFor(() => expect(asked(s).at(-1)).toEqual({}));
    expect(screen.queryByTestId('list-clear')).toBeNull();
  });

  it('the list works without the numbers, and "Try again" loads a failed list (AC-6.7)', async () => {
    let broken = true;
    await open({
      [`GET ${ALL}/figures`]: () => problem(400, 'SOMETHING'),
      [LIST]: () => (broken ? problem(400, 'SOMETHING') : json(page([row()]))),
    });
    expect(await screen.findByText(/The complaints could not be loaded\./)).toBeTruthy();
    expect(screen.queryByTestId('figure-open')).toBeNull();
    broken = false;
    await press('list-retry');
    expect(await screen.findByText('C-1042')).toBeTruthy();
    expect(screen.queryByTestId('raise')).toBeNull();
  });
});
