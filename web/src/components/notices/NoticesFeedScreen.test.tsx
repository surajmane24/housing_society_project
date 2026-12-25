import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { NoticesFeedScreen } from './NoticesFeedScreen';
import { feedItem, HOSTILE, manager, NOTICE_ID, owner, page, treasurer } from './noticeTestData';

const server = (list: () => Response = () => json(page([feedItem()])), me: object = owner) =>
  fakeServer({ 'GET /api/v1/me': () => json(me), 'GET /api/v1/notices': list });
const queries = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === '/api/v1/notices')
    .map((u) => Object.fromEntries(u.searchParams));

describe('notices feed (S-50; F-008 US-8)', () => {
  it('shows title, category, day, the start of the text, the marks as words and the number of files (AC-8.1)', async () => {
    const all = feedItem({ urgent: true, pinned: true, isNew: true, pictures: 1, pdfs: 2 });
    const s = server(() => json(page([all, feedItem({ id: 'n2', title: 'Parking rules' })])));
    renderApp(<NoticesFeedScreen />, { fetch: s.fetch });
    const [first, second] = await screen.findAllByTestId('notice-card');
    expect(within(first!).getByRole('link', { name: 'Water supply shut on 26 December' })).toHaveAttribute(
      'href',
      `/notices/${NOTICE_ID}`,
    );
    expect(within(first!).getByText('Water and electricity · 24-Dec-2026 · 1 picture · 2 PDFs')).toBeInTheDocument();
    expect(within(first!).getByText('The tank will be cleaned on Saturday.')).toBeInTheDocument();
    expect(within(first!).getByTestId('notice-marks')).toHaveTextContent('UrgentPinnedNew');
    expect(within(second!).getByText('Water and electricity · 24-Dec-2026')).toBeInTheDocument();
    expect(within(second!).queryByTestId('notice-marks')).toBeNull();
    expect(queries(s)[0]).toEqual({ size: '20' });
  });

  it('shows what was typed as characters and leaves out a type it does not know (AC-9.2, C-6)', async () => {
    const s = server(() =>
      json(page([feedItem({ title: '<b>Hi</b>', textStart: HOSTILE }), { ...feedItem(), id: 'x', type: 'BANNER' }])),
    );
    renderApp(<NoticesFeedScreen />, { fetch: s.fetch });
    const card = await screen.findByTestId('notice-card');
    expect(within(card).getByRole('link')).toHaveTextContent('<b>Hi</b>');
    expect(card).toHaveTextContent('<img src=x onerror=alert(1)>');
    expect(card.querySelector('b, img, script')).toBeNull();
  });

  it('filters by category and "Unread only", searches from 2 characters on, and has a no-match state (AC-8.2, 8.4)', async () => {
    const s = server(() => json(page([])));
    renderApp(<NoticesFeedScreen />, { fetch: s.fetch });
    expect(await screen.findByText('No notices yet')).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Category'), 'Meetings');
    await userEvent.click(screen.getByLabelText('Unread only'));
    await waitFor(() => expect(queries(s).at(-1)).toEqual({ category: 'MEETINGS', unreadOnly: 'true', size: '20' }));
    expect(await screen.findByText('No notice fits these filters.')).toBeInTheDocument();
    await userEvent.type(screen.getByLabelText('Search'), 'w');
    expect(await screen.findByText('Type 2 to 100 characters to search.')).toBeInTheDocument();
    await userEvent.type(screen.getByLabelText('Search'), 'a');
    await waitFor(() => expect(queries(s).at(-1)).toMatchObject({ q: 'wa' }));
    expect(queries(s).some((q) => q.q === 'w')).toBe(false);
    await userEvent.click(screen.getByRole('button', { name: 'Clear filters' }));
    await waitFor(() => expect(screen.getByLabelText('Unread only')).not.toBeChecked());
  });

  it('offers "Try again" after a failure', async () => {
    let answer = () => problem(400, 'VALIDATION_FAILED');
    renderApp(<NoticesFeedScreen />, { fetch: server(() => answer()).fetch });
    expect(await screen.findByText('The notices could not be loaded.')).toBeInTheDocument();
    answer = () => json(page([feedItem()]));
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByTestId('notice-card')).toBeInTheDocument();
  });

  it('a person without a flat reads why there is nothing, not an error and no list (AC-10.4)', async () => {
    renderApp(<NoticesFeedScreen />, { fetch: server(() => problem(403, 'NOTICES_NOT_LINKED')).fetch });
    expect(await screen.findByTestId('notices-not-linked')).toHaveTextContent(
      'Notices appear here once the committee has linked you to your flat.',
    );
    expect(screen.queryByRole('alert')).toBeNull();
    expect(screen.queryByLabelText('Search')).toBeNull();
  });

  it('a person whose link has ended meanwhile does not keep the old list on the page (AC-10.3)', async () => {
    let answer = () => json(page([feedItem()]));
    renderApp(<NoticesFeedScreen />, { fetch: server(() => answer()).fetch });
    await screen.findByTestId('notice-card');
    answer = () => problem(403, 'NOTICES_NOT_LINKED');
    window.dispatchEvent(new Event('visibilitychange'));
    expect(await screen.findByTestId('notices-not-linked')).toBeInTheDocument();
    expect(screen.queryByTestId('notice-card')).toBeNull();
  });

  it.each([
    ['a manager', manager, true],
    ['the Treasurer', treasurer, false],
    ['an owner', owner, false],
  ])('"All notices" and "New notice" for %s: %s (AC-7.5)', async (_who, me, shown) => {
    renderApp(<NoticesFeedScreen />, { fetch: server(undefined, me).fetch });
    await screen.findByTestId('notice-card');
    if (shown) await screen.findByRole('link', { name: 'All notices' });
    expect(
      screen.queryAllByRole('link', { name: /All notices|New notice/ }).map((a) => a.getAttribute('href')),
    ).toEqual(shown ? ['/notices/all', '/notices/new'] : []);
  });
});
