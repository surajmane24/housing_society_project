import type { NoticeListItem } from '@hsp/shared/api';
import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { AllNoticesScreen } from './AllNoticesScreen';
import { manager, NOTICE_ID, page, treasurer } from './noticeTestData';

const item = (over: Partial<NoticeListItem> = {}): NoticeListItem => ({
  id: NOTICE_ID,
  title: 'Water supply shut on 26 December',
  category: 'WATER_ELECTRICITY',
  state: 'PUBLISHED',
  urgent: true,
  pinned: true,
  publishedAt: '2026-12-24T13:10:00Z',
  showUntil: '2026-12-26',
  files: 2,
  read: { read: 132, readers: 410 },
  ...over,
});
const draft = item({
  id: 'n2',
  title: '<i>AGM</i> agenda',
  category: 'MEETINGS',
  state: 'DRAFT',
  urgent: false,
  pinned: false,
  publishedAt: null as never,
  showUntil: null as never,
  files: 0,
  read: null as never,
});
const server = (list: () => Response = () => json(page([item(), draft])), me: object = manager) =>
  fakeServer({ 'GET /api/v1/me': () => json(me), 'GET /api/v1/all-notices': list });
const queries = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === '/api/v1/all-notices')
    .map((u) => Object.fromEntries(u.searchParams));

describe('all notices (S-52; F-008 US-7)', () => {
  it('shows every value of a notice and of a draft, newest first (AC-7.1)', async () => {
    const s = server();
    renderApp(<AllNoticesScreen />, { fetch: s.fetch });
    const link = await screen.findByRole('link', { name: 'Water supply shut on 26 December' });
    expect(link).toHaveAttribute('href', `/notices/${NOTICE_ID}`);
    expect(queries(s)[0]).toEqual({ sort: 'publishedAt,desc', size: '20' });
    const [, first, second] = screen.getAllByRole('row');
    for (const text of ['UrgentPinned', 'Water and electricity', 'Published', '24-Dec-2026', '26-Dec-2026'])
      expect(first).toHaveTextContent(text);
    expect(within(first!).getAllByRole('cell')[5]).toHaveTextContent('2');
    await waitFor(() => expect(within(first!).getAllByRole('cell')[6]).toHaveTextContent('132 of 410'));
    expect(within(second!).getAllByRole('cell')[6]).toHaveTextContent('–');
    for (const text of ['<i>AGM</i> agenda', 'Meetings', 'Draft', 'Not published', '–'])
      expect(second).toHaveTextContent(text);
    expect(document.querySelector('i')).toBeNull();
    expect(screen.getByRole('link', { name: 'New notice' })).toHaveAttribute('href', '/notices/new');
  });

  it('has no numbers of readers for a person who may not see them (AC-11.6)', async () => {
    const me = { ...manager, permissions: manager.permissions.filter((p) => p !== 'NOTICE_READS_VIEW') };
    renderApp(<AllNoticesScreen />, { fetch: server(() => json(page([item({ read: null as never })])), me).fetch });
    await screen.findByRole('link', { name: 'Water supply shut on 26 December' });
    expect(screen.queryByRole('columnheader', { name: 'Read' })).toBeNull();
  });

  it('filters by status and category, sorts by the published time and searches (AC-7.2)', async () => {
    const s = server(() => json(page([])));
    renderApp(<AllNoticesScreen />, { fetch: s.fetch });
    expect(await screen.findByText('No notices yet')).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Status'), 'Expired');
    await userEvent.selectOptions(screen.getByLabelText('Category'), 'News');
    await userEvent.type(screen.getByLabelText('Search'), '100%');
    await waitFor(() =>
      expect(queries(s).at(-1)).toEqual({
        status: 'EXPIRED',
        category: 'NEWS',
        q: '100%',
        sort: 'publishedAt,desc',
        size: '20',
      }),
    );
    expect(await screen.findByText('No notice fits these filters.')).toBeInTheDocument();
  });

  it('turns the order round', async () => {
    const s = server();
    renderApp(<AllNoticesScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Sort by Published' }));
    await waitFor(() => expect(queries(s).at(-1)!.sort).toBe('publishedAt,asc'));
  });

  it('offers "Try again" after a failure (AC-7.4)', async () => {
    renderApp(<AllNoticesScreen />, { fetch: server(() => problem(400, 'VALIDATION_FAILED')).fetch });
    expect(await screen.findByText('The notices could not be loaded.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });

  it('is not for the Treasurer, who only reads (AC-7.5)', async () => {
    const s = server(undefined, treasurer);
    renderApp(
      <RequirePermission permission="NOTICES_MANAGE">
        <AllNoticesScreen />
      </RequirePermission>,
      { fetch: s.fetch },
    );
    expect(await screen.findByTestId('forbidden')).toHaveTextContent('You do not have access');
    expect(s.count('GET /api/v1/all-notices')).toBe(0);
  });
});
