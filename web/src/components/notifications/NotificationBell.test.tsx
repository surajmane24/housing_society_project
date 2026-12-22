import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { NotificationBell } from './NotificationBell';
import { resident } from './notificationTestData';

describe('Notification bell (AC-4.2)', () => {
  it('shows the unread count and links to the inbox', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items/unread-count': () => json({ count: 7 }),
    });
    renderApp(<NotificationBell />, { fetch: s.fetch });
    expect(await screen.findByTestId('unread-count')).toHaveTextContent('7');
    expect(screen.getByRole('link', { name: 'Notifications, 7 unread' })).toHaveAttribute('href', '/notifications');
  });

  it('shows 99+ above 99 and nothing for none', async () => {
    const many = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items/unread-count': () => json({ count: 150 }),
    });
    const { unmount } = renderApp(<NotificationBell />, { fetch: many.fetch });
    expect(await screen.findByTestId('unread-count')).toHaveTextContent('99+');
    unmount();
    const none = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items/unread-count': () => json({ count: 0 }),
    });
    renderApp(<NotificationBell />, { fetch: none.fetch });
    expect(await screen.findByRole('link', { name: 'Notifications, none unread' })).toBeInTheDocument();
    expect(screen.queryByTestId('unread-count')).toBeNull();
  });

  it('is not there without NOTIFICATIONS_OWN and asks nothing', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json(ME) });
    renderApp(<NotificationBell />, { fetch: s.fetch });
    await new Promise((r) => setTimeout(r, 50));
    expect(screen.queryByTestId('notification-bell')).toBeNull();
    expect(s.count('GET /api/v1/me/inbox-items/unread-count')).toBe(0);
  });
});
