import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { ReminderSettingsSection } from './ReminderSettingsSection';

const treasurer = { ...ME, roles: ['TREASURER'], permissions: ['PROFILE_OWN', 'NOTIFICATION_SETTINGS_MANAGE'] };
const defaults = {
  autoDuesReminders: false,
  dueSoonDays: 3,
  overdueRepeatDays: 7,
  tenantsIncluded: true,
  residentBillPayment: true,
  channels: { email: 'SET_UP', push: 'NOT_SET_UP' },
};

describe('reminder settings (S-38, AC-11.1 to AC-11.4)', () => {
  it('shows the defaults and which channels are set up', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(treasurer),
      'GET /api/v1/notification-settings': () => json(defaults),
    });
    renderApp(<ReminderSettingsSection />, { fetch: s.fetch });
    expect(await screen.findByLabelText('Days before the due date')).toHaveValue('3');
    expect(screen.getByLabelText('Repeat overdue reminders every (days)')).toHaveValue('7');
    expect(screen.getByLabelText('Send dues reminders automatically')).not.toBeChecked();
    expect(screen.getByLabelText('Tenants get bill, payment and dues messages')).toBeChecked();
    expect(screen.getByText('E-mail: set up')).toBeInTheDocument();
    expect(screen.getByText('Push: not set up')).toBeInTheDocument();
  });

  it('shows nothing and asks for nothing to a person without the permission', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json({ ...ME, permissions: ['PROFILE_OWN', 'BILLING_MANAGE'] }) });
    const { container } = renderApp(<ReminderSettingsSection />, { fetch: s.fetch });
    await waitFor(() => expect(s.count('GET /api/v1/me')).toBe(1));
    expect(container).toBeEmptyDOMElement();
    expect(s.count('GET /api/v1/notification-settings')).toBe(0);
  });

  it('refuses 16 days and 2 days next to the field and sends nothing', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(treasurer),
      'GET /api/v1/notification-settings': () => json(defaults),
    });
    renderApp(<ReminderSettingsSection />, { fetch: s.fetch });
    const soon = await screen.findByLabelText('Days before the due date');
    await userEvent.clear(soon);
    await userEvent.type(soon, '16');
    const repeat = screen.getByLabelText('Repeat overdue reminders every (days)');
    await userEvent.clear(repeat);
    await userEvent.type(repeat, '2');
    await userEvent.click(screen.getByRole('button', { name: 'Save notification settings' }));
    expect(await screen.findAllByText('This number is too large')).toHaveLength(2);
    expect(s.count('PUT /api/v1/notification-settings')).toBe(0);
  });

  it('saves with no version the first time and with the version after, then says so', async () => {
    let saved: unknown;
    const s = fakeServer({
      'GET /api/v1/me': () => json(treasurer),
      'GET /api/v1/notification-settings': () => json(defaults),
      'PUT /api/v1/notification-settings': async (r) => {
        saved = await r.clone().json();
        return json({ ...defaults, autoDuesReminders: true, dueSoonDays: 5, version: 0 });
      },
    });
    renderApp(<ReminderSettingsSection />, { fetch: s.fetch });
    await userEvent.click(await screen.findByLabelText('Send dues reminders automatically'));
    const soon = screen.getByLabelText('Days before the due date');
    await userEvent.clear(soon);
    await userEvent.type(soon, '5');
    await userEvent.click(screen.getByRole('button', { name: 'Save notification settings' }));
    expect(await screen.findByText('The notification settings are saved.')).toBeInTheDocument();
    expect(saved).toEqual({
      autoDuesReminders: true,
      dueSoonDays: 5,
      overdueRepeatDays: 7,
      tenantsIncluded: true,
      residentBillPayment: true,
    });
    expect(screen.getByLabelText('Days before the due date')).toHaveValue('5');
  });

  it('says so when somebody else changed the settings in between', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(treasurer),
      'GET /api/v1/notification-settings': () => json({ ...defaults, version: 4 }),
      'PUT /api/v1/notification-settings': () => problem(409, 'CONCURRENT_MODIFICATION'),
    });
    renderApp(<ReminderSettingsSection />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Save notification settings' }));
    expect(await screen.findByText(/Somebody else changed these settings/)).toBeInTheDocument();
    expect(
      (s.calls.find((c) => c.key === 'PUT /api/v1/notification-settings')!.body as { version: number }).version,
    ).toBe(4);
  });
});
