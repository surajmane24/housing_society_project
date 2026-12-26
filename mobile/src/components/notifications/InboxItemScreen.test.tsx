import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME, problem } from '@/test/server';
import { InboxItemScreen } from './InboxItemScreen';

const mockPush = jest.fn();
const mockReplace = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush, replace: mockReplace }) }));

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

beforeEach(() => {
  mockPush.mockClear();
  mockReplace.mockClear();
});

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

  const from = (source: object) =>
    fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items/n1': () => json(details({ source })),
      'POST /api/v1/me/inbox-items/n1/read': () => json(details({ read: true, source })),
    });

  it('"Open" of a notice leads to the notice (F-008 AC-9.10)', async () => {
    await renderApp(<InboxItemScreen id="n1" />, { fetch: from({ kind: 'NOTICE', id: 'x1', available: true }).fetch });
    await fireEvent.press(await screen.findByTestId('inbox-open'));
    expect(mockPush).toHaveBeenCalledWith('/notices/x1');
    expect(mockReplace).not.toHaveBeenCalled();
  });

  it('after a tap on a push an available notice opens at once, and the item is marked read (F-008 AC-9.10)', async () => {
    const s = from({ kind: 'NOTICE', id: 'x1', available: true });
    await renderApp(<InboxItemScreen id="n1" fromPush />, { fetch: s.fetch });
    await waitFor(() => expect(mockReplace).toHaveBeenCalledWith('/notices/x1'));
    await waitFor(() => expect(s.count('POST /api/v1/me/inbox-items/n1/read')).toBe(1));
    expect(mockReplace).toHaveBeenCalledTimes(1);
  });

  it('"Open" of a complaint leads to the complaint (F-009 AC-4.8)', async () => {
    const source = { kind: 'COMPLAINT', id: 'c1', available: true };
    await renderApp(<InboxItemScreen id="n1" />, { fetch: from(source).fetch });
    await fireEvent.press(await screen.findByTestId('inbox-open'));
    expect(mockPush).toHaveBeenCalledWith('/complaints/c1');
    expect(mockReplace).not.toHaveBeenCalled();
  });

  it('after a tap on a push an available complaint opens at once, and the item is marked read (F-009 AC-4.8)', async () => {
    const s = from({ kind: 'COMPLAINT', id: 'c1', available: true });
    await renderApp(<InboxItemScreen id="n1" fromPush />, { fetch: s.fetch });
    await waitFor(() => expect(mockReplace).toHaveBeenCalledWith('/complaints/c1'));
    await waitFor(() => expect(s.count('POST /api/v1/me/inbox-items/n1/read')).toBe(1));
    expect(mockReplace).toHaveBeenCalledTimes(1);
  });

  it('"Open" of the weekly summary leads to the late complaints (F-009 AC-13.11)', async () => {
    const source = { kind: 'COMPLAINT_LIST', id: 's1', available: true };
    await renderApp(<InboxItemScreen id="n1" />, { fetch: from(source).fetch });
    await fireEvent.press(await screen.findByTestId('inbox-open'));
    expect(mockPush).toHaveBeenCalledWith('/complaints?pastTarget=true');
  });

  it('a complaint that is no longer available has no "Open" (F-009 AC-5.12)', async () => {
    const source = { kind: 'COMPLAINT', id: 'c1', available: false };
    await renderApp(<InboxItemScreen id="n1" fromPush />, { fetch: from(source).fetch });
    expect(await screen.findByText('This is no longer available.')).toBeTruthy();
    expect(screen.queryByTestId('inbox-open')).toBeNull();
    expect(mockReplace).not.toHaveBeenCalled();
  });

  it.each([
    ['a notice that is no longer available', { kind: 'NOTICE', id: 'x1', available: false }],
    ['a bill (F-010 AC-7.3)', { kind: 'BILL', id: 'b1', available: true }],
  ])('after a tap on a push the item stays open for %s', async (_what, source) => {
    const s = from(source);
    await renderApp(<InboxItemScreen id="n1" fromPush />, { fetch: s.fetch });
    await waitFor(() => expect(s.count('POST /api/v1/me/inbox-items/n1/read')).toBe(1));
    expect(screen.getByTestId('inbox-item-body')).toBeTruthy();
    expect(mockReplace).not.toHaveBeenCalled();
  });
});
