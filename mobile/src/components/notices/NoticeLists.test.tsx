import { fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, problem } from '@/test/server';
import { AllNoticesScreen } from './AllNoticesScreen';
import { NoticesFeedScreen } from './NoticesFeedScreen';
import { feedItem, HOSTILE, listItem, manager, owner, page, treasurer } from './noticeTestData';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));
beforeEach(() => mockPush.mockClear());

const FEED = '/api/v1/notices';
const ALL = '/api/v1/all-notices';
const server = (path: string, list: () => Response, me: object = owner) =>
  fakeServer({ 'GET /api/v1/me': () => json(me), [`GET ${path}`]: list });
const queries = (s: { fetch: unknown }, path: string) =>
  (s.fetch as jest.Mock).mock.calls
    .map(([r]) => new URL((r as Request).url))
    .filter((u) => u.pathname === path)
    .map((u) => Object.fromEntries(u.searchParams));

describe('notices feed on the phone (S-50; F-008 US-8)', () => {
  it('shows the cards with marks as words, opens one, and leaves out an unknown type (AC-8.1, C-6)', async () => {
    const s = server(FEED, () =>
      json(
        page([
          feedItem({ urgent: true, pinned: true, isNew: true, pictures: 1, pdfs: 2, textStart: HOSTILE }),
          { ...feedItem({ id: 'x' }), type: 'BANNER' },
        ]),
      ),
    );
    await renderApp(<NoticesFeedScreen />, { fetch: s.fetch });
    const card = within(await screen.findByTestId('notice-n1'));
    for (const text of [
      'Urgent',
      'Pinned',
      'New',
      'Water supply shut on 26 December',
      'Water and electricity · 24-Dec-2026 · 1 picture · 2 PDFs',
      HOSTILE,
    ])
      expect(card.getByText(text)).toBeTruthy();
    expect(screen.queryByTestId('notice-x')).toBeNull();
    await fireEvent.press(screen.getByTestId('notice-n1'));
    expect(mockPush).toHaveBeenCalledWith('/notices/n1');
  });

  it('filters by category and unread, searches from 2 characters on, and has its empty states (AC-8.2, 8.4)', async () => {
    const s = server(FEED, () => json(page([])));
    await renderApp(<NoticesFeedScreen />, { fetch: s.fetch });
    expect(await screen.findByText('No notices yet')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('filter-category-MEETINGS'));
    await fireEvent.press(screen.getByTestId('filter-unread-true'));
    await waitFor(() =>
      expect(queries(s, FEED).at(-1)).toEqual({ category: 'MEETINGS', unreadOnly: 'true', size: '20' }),
    );
    expect(await screen.findByText('No notice fits these filters.')).toBeTruthy();
    await fireEvent.changeText(screen.getByTestId('search'), 'w');
    expect(await screen.findByTestId('search-hint')).toBeTruthy();
    await fireEvent.changeText(screen.getByTestId('search'), 'wa');
    await waitFor(() => expect(queries(s, FEED).at(-1)).toMatchObject({ q: 'wa' }));
    expect(queries(s, FEED).some((q) => q.q === 'w')).toBe(false);
  });

  it('offers "Try again" after a failure', async () => {
    await renderApp(<NoticesFeedScreen />, { fetch: server(FEED, () => problem(400, 'VALIDATION_FAILED')).fetch });
    expect(await screen.findByText('The notices could not be loaded.')).toBeTruthy();
    expect(screen.getByTestId('list-retry')).toBeTruthy();
  });

  it('a person without a flat reads why there is nothing (AC-10.4)', async () => {
    await renderApp(<NoticesFeedScreen />, { fetch: server(FEED, () => problem(403, 'NOTICES_NOT_LINKED')).fetch });
    expect((await screen.findByTestId('notices-not-linked')).props.children).toBe(
      'Notices appear here once the committee has linked you to your flat.',
    );
    expect(screen.queryByTestId('search')).toBeNull();
  });

  it.each([
    ['a manager', manager, true],
    ['the Treasurer', treasurer, false],
    ['an owner', owner, false],
  ])('the way to all notices for %s: %s; nobody writes on the phone (AC-7.5, Q17)', async (_who, me, shown) => {
    await renderApp(<NoticesFeedScreen />, { fetch: server(FEED, () => json(page([feedItem()])), me).fetch });
    await screen.findByTestId('notice-n1');
    if (shown) {
      await fireEvent.press(await screen.findByTestId('all-notices'));
      expect(mockPush).toHaveBeenCalledWith('/notices/all');
    } else expect(screen.queryByTestId('all-notices')).toBeNull();
    expect(screen.queryByText('New notice')).toBeNull();
  });
});

describe('all notices on the phone (S-52; F-008 US-7)', () => {
  it('shows every value of a notice and of a draft (AC-7.1), and opens one', async () => {
    const draft = listItem({
      id: 'n2',
      title: 'AGM agenda',
      state: 'DRAFT',
      pinned: false,
      publishedAt: null as never,
      showUntil: null as never,
      files: 0,
      read: null as never,
    });
    const s = server(ALL, () => json(page([listItem(), draft])), manager);
    await renderApp(<AllNoticesScreen />, { fetch: s.fetch });
    const first = within(await screen.findByTestId('notice-n1'));
    for (const text of [
      'Pinned',
      'Published',
      'Water and electricity · 24-Dec-2026',
      'Show until: 26-Dec-2026 · Files: 2',
    ])
      expect(first.getByText(text)).toBeTruthy();
    expect(await first.findByText('Read: 132 of 410')).toBeTruthy();
    const second = within(screen.getByTestId('notice-n2'));
    for (const text of ['Draft', 'Water and electricity · Not published', 'Show until: – · Files: 0'])
      expect(second.getByText(text)).toBeTruthy();
    expect(second.queryByText(/^Read/)).toBeNull();
    expect(queries(s, ALL)[0]).toEqual({ sort: 'publishedAt,desc', size: '20' });
    await fireEvent.press(screen.getByTestId('notice-n2'));
    expect(mockPush).toHaveBeenCalledWith('/notices/n2');
  });

  it('filters by status and category and turns the order round (AC-7.2)', async () => {
    const s = server(ALL, () => json(page([])), manager);
    await renderApp(<AllNoticesScreen />, { fetch: s.fetch });
    await fireEvent.press(await screen.findByTestId('filter-status-EXPIRED'));
    await fireEvent.press(screen.getByTestId('filter-category-NEWS'));
    await fireEvent.press(screen.getByTestId('sort-publishedAt'));
    await waitFor(() =>
      expect(queries(s, ALL).at(-1)).toEqual({
        status: 'EXPIRED',
        category: 'NEWS',
        sort: 'publishedAt,asc',
        size: '20',
      }),
    );
  });

  it('is not for the Treasurer (AC-7.5)', async () => {
    const s = server(ALL, () => json(page([])), treasurer);
    await renderApp(
      <RequirePermission permission="NOTICES_MANAGE">
        <AllNoticesScreen />
      </RequirePermission>,
      { fetch: s.fetch },
    );
    expect(await screen.findByTestId('forbidden')).toBeTruthy();
    expect(s.count(`GET ${ALL}`)).toBe(0);
  });
});
