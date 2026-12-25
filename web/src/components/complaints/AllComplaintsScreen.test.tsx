import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { AllComplaintsScreen } from './AllComplaintsScreen';
import { ALL, COMPLAINT_ID, handler, item, page, PEOPLE } from './complaintTestData';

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
type Routes = Record<string, (r: Request) => Response | Promise<Response>>;
function open(routes: Routes = {}, props: { pastTarget?: boolean } = {}) {
  const s = fakeServer({
    'GET /api/v1/me': () => json(handler),
    [LIST]: () => json(page([row()])),
    [`GET ${ALL}/figures`]: () => json(FIGURES),
    [`GET ${ALL}/handlers`]: () => json([PEOPLE.asha, PEOPLE.vijay]),
    ...routes,
  });
  renderApp(<AllComplaintsScreen {...props} />, { fetch: s.fetch });
  return s;
}
/** The filters of every request for the list, without the page size. */
const asked = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === ALL)
    .map((u) => {
      u.searchParams.delete('size');
      return u.searchParams.toString();
    });

describe('all complaints (S-58; F-009 US-6)', () => {
  it('shows every fact of a complaint, marks as words (AC-6.1)', async () => {
    open({
      [LIST]: () =>
        json(
          page([
            row({ assignee: PEOPLE.vijay, pastTarget: true, commentCount: 12, title: 'Tap <b>x</b>' }),
            row({
              id: 'c2',
              number: 1041,
              wasAssignedTo: 'Old Name',
              about: 'COMMON_AREA',
              flatLabel: null,
              place: 'Gate',
            }),
            row({ id: 'c3', number: 1040, title: null, status: 'CLOSED', closedHow: 'CONFIRMED', ratingStars: 4 }),
          ]),
        ),
    });
    const link = await screen.findByRole('link', { name: 'C-1042 Tap <b>x</b>' });
    expect(link).toHaveAttribute('href', `/complaints/${COMPLAINT_ID}`);
    const rows = screen.getAllByRole('row').slice(1);
    expect(rows[0]).toHaveTextContent('Water supply and plumbing · A-302');
    expect(rows[0]).toHaveTextContent('Raised on: 20-Dec-2026, Ravi Shah');
    expect(rows[0]).toHaveTextContent('Assigned to: Vijay Rao');
    expect(rows[0]).toHaveTextContent('Solve by: 24-Dec-2026, 12:00 PMPast target');
    expect(rows[0]).toHaveTextContent('Comments: 12');
    expect(rows[1]).toHaveTextContent('Common area (Gate)');
    expect(rows[1]).toHaveTextContent('Assigned to: Unassigned (was Old Name)');
    expect(rows[1]).not.toHaveTextContent('Past target');
    expect(rows[2]).toHaveTextContent('C-1040 Title removed');
    expect(rows[2]).toHaveTextContent('Closed (confirmed by the resident)');
    expect(rows[2]).toHaveTextContent('4 of 5 stars');
  });

  it('reads the numbers of the society and the average (AC-6.4)', async () => {
    open();
    await waitFor(() => expect(screen.getByTestId('figure-open')).toHaveTextContent('6'));
    const bar = within(screen.getByRole('region', { name: 'Complaints now' }));
    expect(bar.getAllByRole('button').map((b) => b.textContent)).toEqual([
      '6Open',
      '5In progress',
      '4Resolved, waiting for the resident',
      '3Past target',
      '2Unassigned',
    ]);
    expect(screen.getByTestId('figure-rating')).toHaveTextContent(
      'Average rating of the last 90 days: 4.2 (38 ratings)',
    );
  });

  it('says "No ratings yet"', async () => {
    open({ [`GET ${ALL}/figures`]: () => json({ ...FIGURES, ratingAverage: null, ratingCount: 0 }) });
    expect(await screen.findByText('No ratings yet')).toBeInTheDocument();
  });

  it.each([
    ['Open', 'status=OPEN'],
    ['In progress', 'status=IN_PROGRESS'],
    ['Resolved, waiting for the resident', 'status=RESOLVED'],
    ['Past target', 'pastTarget=true'],
    ['Unassigned', 'assigned=NONE'],
  ])('a press on "%s" sets exactly its filter and takes the others away (AC-6.4)', async (name, query) => {
    const s = open();
    await screen.findByRole('link', { name: /^C-1042/ });
    await userEvent.selectOptions(screen.getByLabelText('Category'), 'Parking');
    await waitFor(() => expect(asked(s).at(-1)).toBe('category=PARKING'));
    const button = within(screen.getByRole('region', { name: 'Complaints now' })).getByRole('button', {
      name: new RegExp(`\\d${name}$`),
    });
    expect(button).toHaveAttribute('aria-pressed', 'false');
    await userEvent.click(button);
    await waitFor(() => expect(asked(s).at(-1)).toBe(query));
    expect(button).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByLabelText('Category')).toHaveValue('');
  });

  it('every filter reaches the request (AC-6.2, 6.3)', async () => {
    const s = open();
    await screen.findByRole('link', { name: /^C-1042/ });
    await userEvent.click(screen.getByRole('checkbox', { name: 'In progress' }));
    await userEvent.click(screen.getByRole('checkbox', { name: 'Open' }));
    await userEvent.selectOptions(screen.getByLabelText('About'), 'Common area');
    await userEvent.selectOptions(screen.getByLabelText('Assigned to'), 'Vijay Rao');
    await userEvent.selectOptions(screen.getByLabelText('Rating'), '1 or 2 stars');
    fireEvent.change(screen.getByLabelText('Raised from'), { target: { value: '2026-12-01' } });
    fireEvent.change(screen.getByLabelText('Raised to'), { target: { value: '2026-12-24' } });
    await userEvent.click(screen.getByRole('checkbox', { name: 'Past target only' }));
    fireEvent.change(screen.getByLabelText('Search'), { target: { value: 'A-302' } });
    await waitFor(() => expect(asked(s).at(-1)).toContain('q=A-302'));
    expect(Object.fromEntries(new URLSearchParams(asked(s).at(-1)))).toEqual({
      about: 'COMMON_AREA',
      assigned: 'm-vijay',
      rating: 'LOW',
      from: '2026-12-01',
      to: '2026-12-24',
      pastTarget: 'true',
      status: 'IN_PROGRESS',
      q: 'A-302',
    });
    expect(new URLSearchParams(asked(s).at(-1)).getAll('status')).toEqual(['OPEN', 'IN_PROGRESS']);
    await userEvent.selectOptions(screen.getByLabelText('Assigned to'), 'Me');
    await waitFor(() => expect(asked(s).at(-1)).toContain('assigned=ME'));
  });

  it('sorts by the raised time and by "Solve by" (AC-6.2)', async () => {
    const s = open();
    await userEvent.click(await screen.findByRole('button', { name: 'Sort by Solve by' }));
    await waitFor(() => expect(asked(s).at(-1)).toBe('sort=solveBy%2Casc'));
    await userEvent.click(screen.getByRole('button', { name: 'Sort by Raised on' }));
    await waitFor(() => expect(asked(s).at(-1)).toBe('sort=raisedAt%2Casc'));
  });

  it('from the weekly summary it opens with the late ones; the filters can be cleared (AC-13.11)', async () => {
    const s = open({ [LIST]: () => json(page([])) }, { pastTarget: true });
    await userEvent.click(await screen.findByRole('button', { name: /filters/i }));
    await waitFor(() => expect(asked(s)).toEqual(['pastTarget=true', '']));
    expect(await screen.findByText('No complaint has been raised yet')).toBeInTheDocument();
  });

  it('the list works without the numbers, and "Try again" loads a failed list (AC-6.7)', async () => {
    let broken = true;
    open({
      [`GET ${ALL}/figures`]: () => problem(400, 'X'),
      [LIST]: () => (broken ? problem(400, 'X') : json(page([row()]))),
    });
    expect(await screen.findByText('The numbers could not be loaded.')).toBeInTheDocument();
    expect(screen.getByText('The complaints could not be loaded.')).toBeInTheDocument();
    broken = false;
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('link', { name: /^C-1042/ })).toBeInTheDocument();
  });

  it('has no export, no print and no "Raise a complaint" (AC-6.10)', async () => {
    open();
    await screen.findByRole('link', { name: /^C-1042/ });
    expect(screen.queryByRole('button', { name: /export|print|csv|download/i })).toBeNull();
    expect(screen.queryByRole('link', { name: /export|print|csv|download|raise/i })).toBeNull();
  });
});
