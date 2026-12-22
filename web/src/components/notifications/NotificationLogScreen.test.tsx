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
    // the name is in its column (wide screens) and in the line under the time (phones, BUG-4): one is hidden by CSS
    expect((await screen.findAllByText('Asha Rao')).length).toBeGreaterThan(0);
    expect(screen.getAllByText('A-101').length).toBeGreaterThan(0);
    expect(screen.getAllByText(/E-mail: Skipped/).length).toBeGreaterThan(0);
    await userEvent.type(screen.getByLabelText('Recipient name'), 'Asha');
    await screen.findAllByText('Asha Rao');
    await waitFor(() => expect(queries(s).some((q) => q.search === 'Asha')).toBe(true));
  });

  it('BUG-4: on a phone the time is the only column; type link, flat, Recipient and Channels are lines under it', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/notifications': () => json(page([row()])),
    });
    renderApp(<NotificationLogScreen />, { fetch: s.fetch });
    await screen.findAllByText('Asha Rao');
    const headers = screen.getAllByRole('columnheader');
    expect(headers[0]!.className).not.toContain('hidden');
    for (const h of headers.slice(1)) expect(h.className).toContain('hidden sm:table-cell');
    const first = screen.getAllByRole('cell')[0]!;
    const stacked = ['type', 'flat', 'recipient', 'channels'].map((k) => first.querySelector(`[data-stacked="${k}"]`));
    for (const line of stacked) {
      expect(line).not.toBeNull();
      expect(line!.className).toContain('sm:hidden');
      expect(line!.className).toContain('whitespace-normal');
    }
    expect(stacked[0]!.querySelector('a')).toHaveAttribute('href', '/notification-log/n1');
    expect(stacked[2]).toHaveTextContent('Recipient: Asha Rao');
    expect(stacked[3]).toHaveTextContent(/E-mail: Skipped/);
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

  it('T-END: the type is visibly a link, reached with the keyboard, to the row details', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/notifications': () => json(page([row()])),
    });
    renderApp(<NotificationLogScreen />, { fetch: s.fetch });
    await screen.findAllByText('Asha Rao');
    const links = screen.getAllByRole('link', { name: /Dues reminder.*Asha Rao/ });
    expect(links.length).toBeGreaterThan(0);
    for (const l of links) {
      expect(l).toHaveAttribute('href', '/notification-log/n1');
      expect(l.className).toMatch(/(^| )underline( |$)/);
      expect(l.className).toContain('focus-visible:ring-2');
    }
    for (let i = 0; i < 30 && !links.includes(document.activeElement as HTMLElement); i++) await userEvent.tab();
    expect(links).toContain(document.activeElement);
  });

  it('SEC-7: a Delivery skipped because the person is no longer linked shows its reason', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(admin),
      'GET /api/v1/notifications': () =>
        json(page([row({ deliveries: [{ channel: 'EMAIL', status: 'SKIPPED', reason: 'NO_LONGER_LINKED' }] })])),
    });
    renderApp(<NotificationLogScreen />, { fetch: s.fetch });
    expect((await screen.findAllByText('E-mail: Skipped (No longer linked to the flat)')).length).toBeGreaterThan(0);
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
