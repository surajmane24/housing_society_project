import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, renderApp } from '@/test/renderApp';
import { InboxScreen } from './InboxScreen';
import { inboxItem, page, resident } from './notificationTestData';

const queries = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === '/api/v1/me/inbox-items')
    .map((u) => Object.fromEntries(u.searchParams.entries()));

describe('Inbox (S-34; AC-4.1, 4.4, 4.5, 4.9)', () => {
  it('lists the items newest first with a link to each, unread ones marked', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items': () =>
        json(page([inboxItem(), inboxItem({ id: 'n2', title: 'Payment received for A-101', read: true })])),
    });
    renderApp(<InboxScreen />, { fetch: s.fetch });
    expect(await screen.findByRole('link', { name: 'Open notification: New bill for A-101' })).toHaveAttribute(
      'href',
      '/notifications/n1',
    );
    expect(screen.getByRole('link', { name: 'Open notification: Payment received for A-101' })).toHaveAttribute(
      'href',
      '/notifications/n2',
    );
    expect(screen.getAllByText('Unread')).toHaveLength(1);
    expect(screen.getAllByText('01-Dec-2026').length).toBeGreaterThan(0);
  });

  it('says so when there is nothing yet (AC-4.9)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items': () => json(page([])),
    });
    renderApp(<InboxScreen />, { fetch: s.fetch });
    expect(await screen.findByText('No notifications yet.')).toBeInTheDocument();
  });

  it('filters unread only and by Category; a resident does not get the committee Category', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items': () => json(page([inboxItem()])),
    });
    renderApp(<InboxScreen />, { fetch: s.fetch });
    await screen.findByText('New bill for A-101');
    await userEvent.selectOptions(screen.getByLabelText('Unread only'), 'true');
    await userEvent.selectOptions(screen.getByLabelText('Category'), 'BILLS_PAYMENTS');
    expect(screen.queryByRole('option', { name: 'Committee alerts' })).toBeNull();
    await screen.findByText('New bill for A-101');
    expect(queries(s).at(-1)).toEqual({ unreadOnly: 'true', category: 'BILLS_PAYMENTS', size: '20' });
  });

  it('marks all as read (AC-4.4)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items': () => json(page([inboxItem()])),
      'POST /api/v1/me/inbox-items/read-all': () => json({ count: 1 }),
    });
    renderApp(<InboxScreen />, { fetch: s.fetch });
    await screen.findByText('New bill for A-101');
    await userEvent.click(screen.getByRole('button', { name: 'Mark all as read' }));
    expect(s.count('POST /api/v1/me/inbox-items/read-all')).toBe(1);
  });
});
