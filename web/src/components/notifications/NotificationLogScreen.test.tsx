import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, renderApp } from '@/test/renderApp';
import { NotificationLogItemScreen } from './NotificationLogItemScreen';
import { NotificationLogScreen } from './NotificationLogScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'NOTIFICATION_LOG_VIEW', 'NOTIFICATION_LOG_VIEW_ALL'] };
const treasurer = { ...ME, permissions: ['PROFILE_OWN', 'NOTIFICATION_LOG_VIEW'] };

const row = (extra: Record<string, unknown> = {}) => ({
  id: 'n1',
  type: 'DUES_REMINDER',
  category: 'BILLS_PAYMENTS',
  createdAt: '2026-12-10T07:00:00Z',
  flatId: 'f1',
  flatLabel: 'A-101',
  recipientName: 'Asha Rao',
  deliveries: [
    { channel: 'IN_APP', status: 'SENT' },
    { channel: 'EMAIL', status: 'SKIPPED', reason: 'NO_CONFIRMED_EMAIL' },
  ],
  ...extra,
});
const page = (items: unknown[]) => ({ items, page: 0, size: 20, totalItems: items.length });

const queries = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === '/api/v1/notifications')
    .map((u) => Object.fromEntries(u.searchParams.entries()));

describe('Notification log (S-39; AC-13.1, 13.2)', () => {
  it('lists each row with its Channels and sends the recipient search to the server', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/notifications': () => json(page([row()])),
    });
    renderApp(<NotificationLogScreen />, { fetch: s.fetch });
    expect(await screen.findByText('Asha Rao')).toBeInTheDocument();
    expect(screen.getAllByText('A-101').length).toBeGreaterThan(0);
    expect(screen.getAllByText(/E-mail: Skipped/).length).toBeGreaterThan(0);
    await userEvent.type(screen.getByLabelText('Recipient name'), 'Asha');
    await screen.findByText('Asha Rao');
    await waitFor(() => expect(queries(s).some((q) => q.search === 'Asha')).toBe(true));
  });

  it('offers the Treasurer only money and committee Categories, the Admin every one', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(treasurer),
      'GET /api/v1/notifications': () => json(page([])),
    });
    const first = renderApp(<NotificationLogScreen />, { fetch: s.fetch });
    await screen.findByText('No notifications in the last 90 days.');
    const count = (await screen.findByLabelText('Category')).querySelectorAll('option').length;
    first.unmount();
    const s2 = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/notifications': () => json(page([])),
    });
    renderApp(<NotificationLogScreen />, { fetch: s2.fetch });
    await screen.findByText('No notifications in the last 90 days.');
    const all = (await screen.findByLabelText('Category')).querySelectorAll('option').length;
    expect(count).toBe(3);
    expect(all).toBeGreaterThan(count);
  });
});

describe('Notification log details (AC-13.4)', () => {
  it('shows the texts as sent and the masked address, never a full one', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/notifications/n1': () =>
        json({
          ...row(),
          deliveries: [
            { channel: 'IN_APP', status: 'SENT', title: 'Title one', body: 'Body one', attempts: [] },
            {
              channel: 'EMAIL',
              status: 'SENT',
              title: 'Mail subject',
              body: 'Your code is ******',
              addressMasked: 'a***@example.com',
              attempts: [{ at: '2026-12-10T07:00:01Z', result: 'SENT' }],
            },
          ],
        }),
    });
    renderApp(<NotificationLogItemScreen id="n1" />, { fetch: s.fetch });
    expect(await screen.findByText('Mail subject')).toBeInTheDocument();
    expect(screen.getByText('a***@example.com')).toBeInTheDocument();
    expect(screen.getByText('Your code is ******')).toBeInTheDocument();
    expect(screen.queryByText(/\d{6}/)).not.toBeInTheDocument();
  });
});
