import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, problem } from '@/test/server';
import { COMPLAINT_ID, item, MINE, page, resident } from './complaintTestData';
import { MyComplaintsScreen } from './MyComplaintsScreen';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));
beforeEach(() => mockPush.mockClear());

const LIST = `GET ${MINE}`;
async function open(list: (r: Request) => Response) {
  const s = fakeServer({ 'GET /api/v1/me': () => json(resident), [LIST]: list });
  await renderApp(<MyComplaintsScreen />, { fetch: s.fetch });
  return s;
}
const asked = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === MINE)
    .map((u) => Object.fromEntries(u.searchParams));

describe('my complaints on the phone (S-55; F-009 US-4)', () => {
  it('shows number, category, title, about, status, raised on and the last change, and opens one (AC-4.1, 4.6)', async () => {
    const s = await open(() =>
      json(
        page([
          item(),
          item({ id: 'c2', title: 'Gate <b>open</b>', about: 'COMMON_AREA', place: 'Main gate' }),
          item({ id: 'c3', number: 1040, title: null as never, status: 'CLOSED', closedHow: 'AUTO' }),
        ]),
      ),
    );
    const first = await screen.findByTestId(`complaint-${COMPLAINT_ID}`);
    for (const text of [
      'Water leaking in the kitchen',
      'Water supply and plumbing · A-302',
      'Gate <b>open</b>',
      'Water supply and plumbing · Common area (Main gate)',
      'C-1040',
      'Title removed',
      'Closed (closed automatically)',
    ])
      expect(screen.getAllByText(text).length).toBeGreaterThan(0);
    expect(screen.getAllByText('C-1042')).toHaveLength(2);
    expect(screen.getAllByText('Open')).toHaveLength(2);
    expect(screen.getAllByText('Raised on: 20-Dec-2026 · Last change: 22-Dec-2026')).toHaveLength(3);
    await fireEvent.press(first);
    expect(mockPush).toHaveBeenLastCalledWith(`/complaints/${COMPLAINT_ID}`);
    await fireEvent.press(screen.getByTestId('raise'));
    expect(mockPush).toHaveBeenLastCalledWith('/my-complaints/new');
    // never an address of the committee
    expect(s.calls.map((c) => c.key).filter((k) => k.includes('/api/v1/complaints'))).toEqual([]);
  });

  it('starts with "Not closed"; "Closed" and "All" are asked from the server (AC-4.2)', async () => {
    const s = await open(() => json(page([item()])));
    await screen.findByText('C-1042');
    expect(asked(s)).toEqual([{ show: 'NOT_CLOSED', size: '20' }]);
    await fireEvent.press(screen.getByTestId('filter-show-CLOSED'));
    await waitFor(() => expect(asked(s).at(-1)).toEqual({ show: 'CLOSED', size: '20' }));
    await fireEvent.press(screen.getByTestId('filter-show-all'));
    await waitFor(() => expect(asked(s).at(-1)).toEqual({ show: 'ALL', size: '20' }));
  });

  it('searches from 2 characters on and says so before (AC-4.2)', async () => {
    const s = await open(() => json(page([item()])));
    await screen.findByText('C-1042');
    await fireEvent.changeText(screen.getByTestId('search'), '%');
    expect(await screen.findByText('Type 2 to 100 characters to search.')).toBeTruthy();
    await fireEvent.changeText(screen.getByTestId('search'), '%_');
    await waitFor(() => expect(asked(s).at(-1)).toEqual({ show: 'NOT_CLOSED', size: '20', q: '%_' }));
    expect(asked(s)).toHaveLength(2);
  });

  it('nothing raised yet, and no match: different texts (AC-4.5)', async () => {
    await open(() => json(page([])));
    expect(await screen.findByText('You have not raised a complaint yet')).toBeTruthy();
    expect(screen.queryByTestId('list-clear')).toBeNull();
    await fireEvent.press(screen.getByTestId('filter-show-CLOSED'));
    expect(await screen.findByText('No complaint matches these filters.')).toBeTruthy();
    expect(screen.getByTestId('list-clear')).toBeTruthy();
  });

  it('all closed: says where they are, not that there are none (AC-4.5)', async () => {
    const s = await open((r) => json(new URL(r.url).searchParams.get('show') === 'ALL' ? page([item()]) : page([])));
    expect(await screen.findByText('All your complaints are closed. Choose "All" to see them.')).toBeTruthy();
    expect(asked(s)).toContainEqual({ show: 'ALL', size: '1' });
  });

  it('loading failed: "Try again" loads it (AC-4.5)', async () => {
    let broken = true;
    await open(() => (broken ? problem(400, 'SOMETHING') : json(page([item()]))));
    expect(await screen.findByText(/The complaints could not be loaded\./)).toBeTruthy();
    broken = false;
    await fireEvent.press(screen.getByTestId('list-retry'));
    expect(await screen.findByText('C-1042')).toBeTruthy();
  });

  it('a person who is not linked reads what to wait for and gets no "Raise a complaint" (AC-2.8)', async () => {
    await open(() => problem(403, 'COMPLAINTS_NOT_LINKED'));
    expect((await screen.findByTestId('complaints-not-linked')).props.children).toBe(
      'Complaints appear here once the committee has linked you to your flat.',
    );
    expect(screen.queryByTestId('raise')).toBeNull();
  });
});
