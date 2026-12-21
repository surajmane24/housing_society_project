import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { NotificationSettingsSection } from './NotificationSettingsSection';

const sw = (enabled: boolean, locked = false) => ({ enabled, locked });
const settings = (over: Record<string, unknown> = {}) => ({
  categories: [
    { category: 'BILLS_PAYMENTS', inApp: 'ALWAYS', push: sw(true), email: sw(true) },
    { category: 'ACCOUNT', inApp: 'ALWAYS', push: sw(true, true), email: sw(true, true) },
  ],
  email: { address: 'asha@example.test', confirmed: false },
  channels: { push: 'SET_UP', email: 'NOT_SET_UP' },
  devices: 0,
  ...over,
});
const me = { 'GET /api/v1/me': () => json(ME) };

describe('my notification settings (S-36, AC-9.1 to AC-9.6)', () => {
  it('shows each category with push and e-mail switches, the inbox as always on, and Account locked with its reason', async () => {
    const s = fakeServer({ ...me, 'GET /api/v1/me/notification-settings': () => json(settings()) });
    renderApp(<NotificationSettingsSection />, { fetch: s.fetch });
    expect(await screen.findByText('Bills and payments')).toBeInTheDocument();
    expect(screen.getAllByText('In the app: Always on')).toHaveLength(2);
    expect(screen.getByRole('switch', { name: 'Bills and payments: Push' })).toBeChecked();
    expect(screen.getByRole('switch', { name: 'Bills and payments: Push' })).toBeEnabled();
    expect(screen.getByRole('switch', { name: 'Account: Push' })).toBeDisabled();
    expect(screen.getByRole('switch', { name: 'Account: E-mail' })).toBeChecked();
    expect(screen.getByText('Needed for your account')).toBeInTheDocument();
    // the server does not send e-mail yet, and the address is not confirmed
    expect(screen.getByText('E-mail messages are not set up on this server yet.')).toBeInTheDocument();
    expect(screen.getByText('E-mail messages are sent only to a confirmed e-mail address.')).toBeInTheDocument();
    expect(screen.queryByText('Push messages are not set up on this server yet.')).not.toBeInTheDocument();
    expect(screen.getByText('No phone is registered for push messages.')).toBeInTheDocument();
  });

  it('BUG-5: every row has the same layout; the locked reason is a line below the Account row, not a third column', async () => {
    const s = fakeServer({ ...me, 'GET /api/v1/me/notification-settings': () => json(settings()) });
    renderApp(<NotificationSettingsSection />, { fetch: s.fetch });
    await screen.findByText('Bills and payments');
    const rows = screen.getAllByTestId('notification-row');
    expect(rows).toHaveLength(2);
    const line = (row: HTMLElement) => row.firstElementChild as HTMLElement;
    for (const row of rows) {
      expect(row.className).toBe(rows[0]!.className);
      expect(line(row).className).toBe(line(rows[0]!).className);
      expect(line(row)).toContainElement(row.querySelector('[role="switch"]') as HTMLElement);
    }
    const reason = screen.getByTestId('locked-reason');
    expect(reason).toHaveTextContent('Needed for your account');
    expect(reason.parentElement).toBe(rows[1]);
    expect(line(rows[1]!)).not.toContainElement(reason);
    expect(rows[0]!.querySelector('[data-testid="locked-reason"]')).toBeNull();
  });

  it('counts phones, one or many', async () => {
    const s = fakeServer({
      ...me,
      'GET /api/v1/me/notification-settings': () => json(settings({ devices: 2, email: { confirmed: true } })),
    });
    renderApp(<NotificationSettingsSection />, { fetch: s.fetch });
    expect(await screen.findByText('Phones registered for push messages: 2.')).toBeInTheDocument();
    expect(screen.queryByText('E-mail messages are sent only to a confirmed e-mail address.')).not.toBeInTheDocument();
  });

  it('saves one switch at once and shows the answer of the server', async () => {
    let sent: unknown;
    const s = fakeServer({
      ...me,
      'GET /api/v1/me/notification-settings': () => json(settings()),
      'PUT /api/v1/me/notification-settings': async (r) => {
        sent = await r.clone().json();
        return json(
          settings({
            categories: [
              { category: 'BILLS_PAYMENTS', inApp: 'ALWAYS', push: sw(false), email: sw(true) },
              { category: 'ACCOUNT', inApp: 'ALWAYS', push: sw(true, true), email: sw(true, true) },
            ],
          }),
        );
      },
    });
    renderApp(<NotificationSettingsSection />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('switch', { name: 'Bills and payments: Push' }));
    await waitFor(() => expect(screen.getByRole('switch', { name: 'Bills and payments: Push' })).not.toBeChecked());
    expect(sent).toEqual({ preferences: [{ category: 'BILLS_PAYMENTS', channel: 'PUSH', enabled: false }] });
    expect(screen.getByRole('switch', { name: 'Bills and payments: E-mail' })).toBeChecked();
  });

  it('keeps the old switch and says so when the save fails', async () => {
    const s = fakeServer({
      ...me,
      'GET /api/v1/me/notification-settings': () => json(settings()),
      'PUT /api/v1/me/notification-settings': () => problem(400, 'PREFERENCE_LOCKED'),
    });
    renderApp(<NotificationSettingsSection />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('switch', { name: 'Bills and payments: E-mail' }));
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(screen.getByRole('switch', { name: 'Bills and payments: E-mail' })).toBeChecked();
  });

  it('says so when the settings cannot be loaded', async () => {
    const s = fakeServer(me);
    renderApp(<NotificationSettingsSection />, { fetch: s.fetch });
    expect(await screen.findByText('Your notification settings could not be loaded.')).toBeInTheDocument();
  });
});
