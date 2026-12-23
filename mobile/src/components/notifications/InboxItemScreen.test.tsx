import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME, problem } from '@/test/server';
import { InboxItemScreen } from './InboxItemScreen';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));

const resident = { ...ME, roles: ['OWNER'], permissions: ['PROFILE_OWN', 'NOTIFICATIONS_OWN'], flatLabels: ['A-101'] };
const details = (over: Record<string, unknown> = {}) => ({
  id: 'n1',
  type: 'BILL_ISSUED',
  category: 'BILLS_PAYMENTS',
  title: 'New bill for A-101',
  bodyStart: 'New bill',
  body: 'New bill for A-101\nDue 10-Jan-2027',
  createdAt: '2026-12-01T01:00:00Z',
  read: false,
  flatLabel: 'A-101',
  ...over,
});

beforeEach(() => mockPush.mockClear());

describe('One notification on the phone (S-35; AC-4.3, 4.6)', () => {
  it('shows the text, marks it read once and opens the bill', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items/n1': () => json(details({ source: { kind: 'BILL', id: 'b1', available: true } })),
      'POST /api/v1/me/inbox-items/n1/read': () =>
        json(details({ read: true, source: { kind: 'BILL', id: 'b1', available: true } })),
    });
    await renderApp(<InboxItemScreen id="n1" />, { fetch: s.fetch });
    expect((await screen.findByTestId('inbox-item-body')).props.children).toBe('New bill for A-101\nDue 10-Jan-2027');
    await waitFor(() => expect(s.count('POST /api/v1/me/inbox-items/n1/read')).toBe(1));
    await fireEvent.press(screen.getByTestId('inbox-open'));
    expect(mockPush).toHaveBeenCalledWith('/my-bills/b1');
  });

  it('a CHARGE_ISSUED item opens the one-time bill in My bills (F-006 AC-7.2)', async () => {
    const item = details({
      type: 'CHARGE_ISSUED',
      title: 'New charge for A-101',
      body: 'New charge for A-101: <b>Lift</b> & pump, ₹10,000.00, due 07-Jan-2027',
      read: true,
      source: { kind: 'BILL', id: 'b9', available: true },
    });
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items/n1': () => json(item),
    });
    await renderApp(<InboxItemScreen id="n1" />, { fetch: s.fetch });
    expect((await screen.findByTestId('inbox-item-body')).props.children).toBe(
      'New charge for A-101: <b>Lift</b> & pump, ₹10,000.00, due 07-Jan-2027',
    );
    await fireEvent.press(screen.getByTestId('inbox-open'));
    expect(mockPush).toHaveBeenCalledWith('/my-bills/b9');
  });

  it('a Source no longer available shows a note and no Open; a read item is not posted again', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items/n1': () =>
        json(details({ read: true, source: { kind: 'PAYMENT', id: 'p1', available: false } })),
    });
    await renderApp(<InboxItemScreen id="n1" />, { fetch: s.fetch });
    expect(await screen.findByText('This is no longer available.')).toBeTruthy();
    expect(screen.queryByTestId('inbox-open')).toBeNull();
    expect(s.count('POST /api/v1/me/inbox-items/n1/read')).toBe(0);
  });

  it('an item that is not mine is not found (AC-4.8)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items/n9': () => problem(404, 'NOT_FOUND'),
    });
    await renderApp(<InboxItemScreen id="n9" />, { fetch: s.fetch });
    expect(await screen.findByText('This notification was not found.')).toBeTruthy();
  });
});
