import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { HomeScreen } from '@/components/home/HomeScreen';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME } from '@/test/server';
import { InboxScreen } from './InboxScreen';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));

const resident = { ...ME, roles: ['OWNER'], permissions: ['PROFILE_OWN', 'NOTIFICATIONS_OWN'], flatLabels: ['A-101'] };
const item = (over: Record<string, unknown> = {}) => ({
  id: 'n1',
  type: 'BILL_ISSUED',
  category: 'BILLS_PAYMENTS',
  title: 'New bill for A-101',
  bodyStart: 'New bill for A-101, Dec 2026',
  createdAt: '2026-12-01T01:00:00Z',
  read: false,
  flatLabel: 'A-101',
  ...over,
});
const page = (items: unknown[]) => ({ items, page: 0, size: 20, totalItems: items.length });
const lastQuery = (s: { fetch: unknown }) => {
  const calls = (s.fetch as jest.Mock).mock.calls as [Request][];
  const url = new URL(calls.filter(([r]) => new URL(r.url).pathname === '/api/v1/me/inbox-items').at(-1)![0].url);
  return Object.fromEntries(url.searchParams.entries());
};

beforeEach(() => mockPush.mockClear());

describe('Inbox on the phone (S-34; AC-4.1, 4.4, 4.5, 4.9)', () => {
  it('lists the items, marks the unread one and opens an item', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items': () =>
        json(page([item(), item({ id: 'n2', title: 'Payment received', read: true })])),
    });
    await renderApp(<InboxScreen />, { fetch: s.fetch });
    await screen.findByText('New bill for A-101');
    expect(screen.getAllByText('Unread')).toHaveLength(1);
    await fireEvent.press(screen.getByLabelText('Open notification: Payment received'));
    expect(mockPush).toHaveBeenCalledWith('/notifications/n2');
  });

  it('says so when there is nothing yet (AC-4.9)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items': () => json(page([])),
    });
    await renderApp(<InboxScreen />, { fetch: s.fetch });
    expect(await screen.findByText('No notifications yet.')).toBeTruthy();
  });

  it('filters unread only and by Category, and marks all as read', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items': () => json(page([item()])),
      'POST /api/v1/me/inbox-items/read-all': () => json({ count: 1 }),
    });
    await renderApp(<InboxScreen />, { fetch: s.fetch });
    await screen.findByText('New bill for A-101');
    expect(screen.queryByTestId('filter-category-COMMITTEE_ALERTS')).toBeNull();
    await fireEvent.press(screen.getByTestId('filter-unread-true'));
    await fireEvent.press(screen.getByTestId('filter-category-BILLS_PAYMENTS'));
    await waitFor(() => expect(lastQuery(s)).toEqual({ unreadOnly: 'true', category: 'BILLS_PAYMENTS', size: '20' }));
    await fireEvent.press(screen.getByTestId('mark-all-read'));
    await waitFor(() => expect(s.count('POST /api/v1/me/inbox-items/read-all')).toBe(1));
  });

  it('the home screen shows the unread count next to Notifications, 99+ above 99 (AC-4.2)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items/unread-count': () => json({ count: 120 }),
    });
    await renderApp(<HomeScreen />, { fetch: s.fetch });
    expect((await screen.findByTestId('unread-count')).props.children).toBe('  99+');
    expect(screen.getByTestId('menu-notifications')).toBeTruthy();
  });
});
