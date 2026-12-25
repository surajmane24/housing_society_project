import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { COMPLAINT_ID, item, MINE, page, resident } from './complaintTestData';
import { MyComplaintsScreen } from './MyComplaintsScreen';

const LIST = `GET ${MINE}`;
function open(list: (r: Request) => Response | Promise<Response>) {
  const s = fakeServer({ 'GET /api/v1/me': () => json(resident), [LIST]: list });
  renderApp(<MyComplaintsScreen />, { fetch: s.fetch });
  return s;
}
const asked = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === MINE)
    .map((u) => u.search);

describe('my complaints (S-55; F-009 US-4)', () => {
  it('shows number, category, title, about, status, raised on and the last change (AC-4.1, 4.6)', async () => {
    const s = open(() =>
      json(
        page([
          item(),
          item({
            id: 'c2',
            number: 1041,
            title: 'Gate <b>open</b>',
            about: 'COMMON_AREA',
            flatLabel: null as never,
            place: 'Main gate',
          }),
          item({ id: 'c3', number: 1040, title: null as never, status: 'CLOSED', closedHow: 'AUTO' }),
        ]),
      ),
    );
    const rows = await screen.findAllByTestId('complaint-row');
    expect(rows[0]).toHaveTextContent('C-1042 Water leaking in the kitchen');
    expect(rows[0]).toHaveTextContent('Open · Water supply and plumbing · A-302');
    expect(rows[0]).toHaveTextContent('Raised on: 20-Dec-2026 · Last change: 22-Dec-2026');
    expect(within(rows[0]!).getByRole('link')).toHaveAttribute('href', `/complaints/${COMPLAINT_ID}`);
    expect(rows[1]).toHaveTextContent('Gate <b>open</b>');
    expect(rows[1]).toHaveTextContent('Common area (Main gate)');
    expect(rows[2]).toHaveTextContent('C-1040 Title removed');
    expect(rows[2]).toHaveTextContent('Closed (closed automatically)');
    expect(screen.getByRole('link', { name: 'Raise a complaint' })).toHaveAttribute('href', '/my-complaints/new');
    // never an address of the committee
    expect(s.calls.map((c) => c.key).filter((k) => k.includes('/api/v1/complaints'))).toEqual([]);
  });

  it('starts with "Not closed"; "Closed" and "All" are asked from the server (AC-4.2)', async () => {
    const s = open(() => json(page([item()])));
    await screen.findByTestId('complaint-row');
    expect(asked(s)).toEqual(['?show=NOT_CLOSED&size=20']);
    const show = screen.getByLabelText('Show');
    expect(
      within(show)
        .getAllByRole('option')
        .map((o) => o.textContent),
    ).toEqual(['All', 'Not closed', 'Closed']);
    await userEvent.selectOptions(show, 'Closed');
    await userEvent.selectOptions(show, 'All');
    await waitFor(() =>
      expect(asked(s)).toEqual(['?show=NOT_CLOSED&size=20', '?show=CLOSED&size=20', '?size=20&show=ALL']),
    );
  });

  it('searches from 2 characters on and says so before (AC-4.2)', async () => {
    const s = open(() => json(page([item()])));
    await screen.findByTestId('complaint-row');
    fireEvent.change(screen.getByLabelText('Search'), { target: { value: '%' } });
    expect(await screen.findByText('Type 2 to 100 characters to search.')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Search'), { target: { value: '%_' } });
    await waitFor(() => expect(asked(s).at(-1)).toBe('?show=NOT_CLOSED&size=20&q=%25_'));
    expect(asked(s)).toHaveLength(2);
  });

  it('nothing raised yet, all closed, no match: three different texts (AC-4.5)', async () => {
    let total = 0;
    const s = open((r) =>
      json(new URL(r.url).searchParams.get('show') === 'ALL' ? page(total ? [item()] : [], total) : page([])),
    );
    expect(await screen.findByText('You have not raised a complaint yet')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Clear filters' })).toBeNull();
    await userEvent.selectOptions(screen.getByLabelText('Show'), 'Closed');
    expect(await screen.findByText('No complaint matches these filters.')).toBeInTheDocument();
    total = 1;
    const other = open((r) => json(new URL(r.url).searchParams.get('show') === 'ALL' ? page([item()], 1) : page([])));
    expect(await screen.findByText('All your complaints are closed. Choose "All" to see them.')).toBeInTheDocument();
    expect(asked(other)).toContain('?show=ALL&size=1');
    expect(s.count(LIST)).toBeGreaterThan(1);
  });

  it('loading failed: "Try again" loads it (AC-4.5)', async () => {
    let broken = true;
    open(() => (broken ? problem(400, 'SOMETHING') : json(page([item()]))));
    expect(await screen.findByText('The complaints could not be loaded.')).toBeInTheDocument();
    broken = false;
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByTestId('complaint-row')).toBeInTheDocument();
  });

  it('a person who is not linked reads what to wait for and gets no "Raise a complaint" (AC-2.8)', async () => {
    open(() => problem(403, 'COMPLAINTS_NOT_LINKED'));
    expect(await screen.findByTestId('complaints-not-linked')).toHaveTextContent(
      'Complaints appear here once the committee has linked you to your flat.',
    );
    expect(screen.queryByRole('link', { name: 'Raise a complaint' })).toBeNull();
  });
});
