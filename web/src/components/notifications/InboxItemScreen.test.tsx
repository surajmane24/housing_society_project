import { screen, waitFor } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { InboxItemScreen } from './InboxItemScreen';
import { inboxItem, resident } from './notificationTestData';

const details = (over: Record<string, unknown> = {}) => ({
  ...inboxItem(),
  body: 'New bill for A-101, Dec 2026: ₹3,837.50\nDue 10-Jan-2027',
  ...over,
});

describe('One notification (S-35; AC-4.3, 4.6)', () => {
  it('shows the full text, marks it read once and leads to the bill', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items/n1': () => json(details({ source: { kind: 'BILL', id: 'b1', available: true } })),
      'POST /api/v1/me/inbox-items/n1/read': () =>
        json(
          details({ read: true, readAt: '2026-12-01T02:00:00Z', source: { kind: 'BILL', id: 'b1', available: true } }),
        ),
    });
    renderApp(<InboxItemScreen id="n1" />, { fetch: s.fetch });
    expect(await screen.findByTestId('inbox-item-body')).toHaveTextContent('Due 10-Jan-2027');
    expect(screen.getByRole('link', { name: 'Open' })).toHaveAttribute('href', '/my-bills/b1');
    await waitFor(() => expect(s.count('POST /api/v1/me/inbox-items/n1/read')).toBe(1));
  });

  it('an item already read is not posted again; a Source no longer available shows a note and no link', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items/n1': () =>
        json(details({ read: true, source: { kind: 'BILL', id: 'b1', available: false } })),
    });
    renderApp(<InboxItemScreen id="n1" />, { fetch: s.fetch });
    expect(await screen.findByText('This is no longer available.')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Open' })).toBeNull();
    expect(s.count('POST /api/v1/me/inbox-items/n1/read')).toBe(0);
  });

  it('another person’s item is simply not found (AC-4.8)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(resident),
      'GET /api/v1/me/inbox-items/n9': () => problem(404, 'NOT_FOUND'),
    });
    renderApp(<InboxItemScreen id="n9" />, { fetch: s.fetch });
    expect(await screen.findByText('This notification was not found.')).toBeInTheDocument();
  });
});
