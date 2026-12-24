import { screen, waitFor } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, problem } from '@/test/server';
import { NoticeScreen } from './NoticeScreen';
import { HOSTILE, manage, manager, notice, NOTICE_ID, owner } from './noticeTestData';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));

const ONE = `GET /api/v1/notices/${NOTICE_ID}`;
const SUMMARY = `${ONE}/reads/summary`;
const server = (answer: () => Response, me: object = owner) =>
  fakeServer({
    'GET /api/v1/me': () => json(me),
    [ONE]: answer,
    [SUMMARY]: () => json({ readers: 410, read: 132, readBeforeUpdate: 14, flats: 120, flatsRead: 96 }),
  });
const open = (s: { fetch: typeof fetch }) => renderApp(<NoticeScreen id={NOTICE_ID} />, { fetch: s.fetch });
const text = (id: string) => screen.getByTestId(id).props.children as unknown;

describe('one notice on the phone (S-51; F-008 US-9)', () => {
  it('shows it as typed, says that opening counts as reading, and nothing of the managers (AC-9.1, 9.2, 9.5, 11.6)', async () => {
    const s = server(() => json(notice({ text: HOSTILE, urgent: true, updatedAt: '2026-12-24T14:35:00Z' })));
    await open(s);
    expect((await screen.findByTestId('notice-title')).props.children).toBe('Water supply shut on 26 December');
    expect(text('notice-text')).toBe(HOSTILE);
    expect(text('notice-category')).toBe('Water and electricity');
    expect(screen.getByText('Urgent')).toBeTruthy();
    await waitFor(() =>
      expect(text('notice-line')).toBe(
        'From the committee of Green Meadows Society · 24-Dec-2026, 6:40 PM · Updated 24-Dec-2026, 8:05 PM',
      ),
    );
    expect(screen.getByText('The committee can see that you opened this notice.')).toBeTruthy();
    expect(screen.queryByTestId('notice-managers')).toBeNull();
    expect(screen.queryByTestId('read-line')).toBeNull();
    expect(s.count(SUMMARY)).toBe(0);
    expect(s.count(ONE)).toBe(1);
  });

  it('a manager also sees the status, the history and the read line, but no action (AC-7.3, 11.1, Q17)', async () => {
    const m = manage('WITHDRAWN', {
      showUntil: '2026-12-26',
      withdrawnBy: { memberId: 'm2', name: 'Ravi Kulkarni' },
      withdrawnAt: '2026-12-24T14:35:00Z',
      withdrawReason: '<b>wrong day</b>',
    });
    await open(server(() => json(notice({ manage: m })), manager));
    await screen.findByTestId('notice-managers');
    for (const value of [
      'Withdrawn',
      '26-Dec-2026',
      'Asha Patil, 24-Dec-2026, 6:10 PM',
      'Ravi Kulkarni, 24-Dec-2026, 8:05 PM',
      '<b>wrong day</b>',
    ])
      expect(screen.getAllByText(value).length).toBeGreaterThan(0);
    expect((await screen.findByTestId('read-line')).props.children).toBe(
      'Read by 132 of 410 people · 96 of 120 flats (14 of them before the last update)',
    );
    expect(screen.getAllByRole('button').map((b) => b.props.accessibilityLabel as string)).toEqual(['Back to notices']);
  });

  it.each([
    ['a draft', 'DRAFT', manager],
    ['no NOTICE_READS_VIEW', 'PUBLISHED', { ...manager, permissions: ['NOTICES_VIEW', 'NOTICES_MANAGE'] }],
  ] as const)('%s: no read line, and it is not asked for (AC-11.6, 11.7)', async (_what, state, me) => {
    const s = server(() => json(notice({ manage: manage(state) })), me);
    await open(s);
    await screen.findByTestId('notice-managers');
    await screen.findByText(/Green Meadows Society/);
    expect(s.count(SUMMARY)).toBe(0);
    expect(screen.queryByTestId('read-line')).toBeNull();
  });

  it('a notice that is withdrawn, expired or unknown is no longer available (AC-6.6, 10.5)', async () => {
    await open(server(() => problem(404, 'NOT_FOUND')));
    expect((await screen.findByTestId('notice-gone')).props.children).toBe('This is no longer available');
    expect(screen.queryByTestId('notice-text')).toBeNull();
  });

  it('a person without a flat reads the text of AC-10.4', async () => {
    await open(server(() => problem(403, 'NOTICES_NOT_LINKED')));
    expect(await screen.findByTestId('notices-not-linked')).toBeTruthy();
  });

  it('without a connection it says so', async () => {
    await open(
      server(() => {
        throw new TypeError('Network request failed');
      }),
    );
    expect(await screen.findByText(/cannot be reached/)).toBeTruthy();
    expect(screen.queryByTestId('notice-gone')).toBeNull();
  });
});
