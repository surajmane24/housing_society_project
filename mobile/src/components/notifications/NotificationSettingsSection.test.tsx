import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME } from '@/test/server';
import { NotificationSettingsSection } from './NotificationSettingsSection';

const sw = (enabled: boolean, locked = false) => ({ enabled, locked });
const settings = (over: Record<string, unknown> = {}) => ({
  categories: [
    { category: 'BILLS_PAYMENTS', inApp: 'ALWAYS', push: sw(true), email: sw(true) },
    { category: 'ACCOUNT', inApp: 'ALWAYS', push: sw(true, true), email: sw(true, true) },
  ],
  email: { address: 'asha@example.test', confirmed: false },
  channels: { push: 'SET_UP', email: 'NOT_SET_UP' },
  devices: 1,
  ...over,
});
const me = { 'GET /api/v1/me': () => json(ME) };

describe('my notification settings on the phone (S-36, AC-9.1 to AC-9.6)', () => {
  it('shows each category with switches, the inbox as always on and Account locked with its reason', async () => {
    const s = fakeServer({ ...me, 'GET /api/v1/me/notification-settings': () => json(settings()) });
    await renderApp(<NotificationSettingsSection />, { fetch: s.fetch });
    expect(await screen.findByText('Bills and payments')).toBeTruthy();
    expect(screen.getAllByText('In the app: Always on')).toHaveLength(2);
    expect(screen.getByTestId('switch-BILLS_PAYMENTS-PUSH').props.value).toBe(true);
    expect(screen.getByTestId('switch-ACCOUNT-PUSH').props.disabled).toBe(true);
    expect(screen.getByTestId('switch-ACCOUNT-EMAIL').props.value).toBe(true);
    expect(screen.getByText('Needed for your account')).toBeTruthy();
    expect(screen.getByText('E-mail messages are not set up on this server yet.')).toBeTruthy();
    expect(screen.getByText('Phones registered for push messages: 1.')).toBeTruthy();
  });

  it('saves a switch at once and shows what the server answers', async () => {
    let sent: unknown;
    const s = fakeServer({
      ...me,
      'GET /api/v1/me/notification-settings': () => json(settings()),
      'PUT /api/v1/me/notification-settings': async (r) => {
        sent = await r.clone().json();
        return json(
          settings({
            categories: [
              { category: 'BILLS_PAYMENTS', inApp: 'ALWAYS', push: sw(true), email: sw(false) },
              { category: 'ACCOUNT', inApp: 'ALWAYS', push: sw(true, true), email: sw(true, true) },
            ],
          }),
        );
      },
    });
    await renderApp(<NotificationSettingsSection />, { fetch: s.fetch });
    fireEvent(await screen.findByTestId('switch-BILLS_PAYMENTS-EMAIL'), 'valueChange', false);
    await waitFor(() => expect(screen.getByTestId('switch-BILLS_PAYMENTS-EMAIL').props.value).toBe(false));
    expect(sent).toEqual({ preferences: [{ category: 'BILLS_PAYMENTS', channel: 'EMAIL', enabled: false }] });
  });

  it('has the Category "Complaints" with a push switch that can be switched off (F-009 AC-14.1)', async () => {
    let sent: unknown;
    const complaints = (on: boolean) =>
      settings({ categories: [{ category: 'COMPLAINTS', inApp: 'ALWAYS', push: sw(on), email: sw(false, true) }] });
    const s = fakeServer({
      ...me,
      'GET /api/v1/me/notification-settings': () => json(complaints(true)),
      'PUT /api/v1/me/notification-settings': async (r) => {
        sent = await r.clone().json();
        return json(complaints(false));
      },
    });
    await renderApp(<NotificationSettingsSection />, { fetch: s.fetch });
    expect(await screen.findByText('Complaints')).toBeTruthy();
    expect(screen.getByText('In the app: Always on')).toBeTruthy();
    expect(screen.getByTestId('switch-COMPLAINTS-PUSH').props).toMatchObject({ value: true, disabled: false });
    fireEvent(screen.getByTestId('switch-COMPLAINTS-PUSH'), 'valueChange', false);
    await waitFor(() => expect(screen.getByTestId('switch-COMPLAINTS-PUSH').props.value).toBe(false));
    expect(sent).toEqual({ preferences: [{ category: 'COMPLAINTS', channel: 'PUSH', enabled: false }] });
  });

  it('says so when the settings cannot be loaded', async () => {
    await renderApp(<NotificationSettingsSection />, { fetch: fakeServer(me).fetch });
    expect(await screen.findByText('Your notification settings could not be loaded.')).toBeTruthy();
  });
});
