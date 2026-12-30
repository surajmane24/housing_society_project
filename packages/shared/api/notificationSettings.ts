import type { HspClient } from './client';
import type { components } from './schema';

type S = components['schemas'];
export type SocietyNotificationSettings = S['SocietyNotificationSettingsView'];
export type SocietyNotificationSettingsInput = S['SocietyNotificationSettingsUpdate'];
export type MyNotificationSettings = S['MyNotificationSettings'];
export type MyNotificationSettingsInput = S['MyNotificationSettingsUpdate'];
export type NotificationLogItem = S['NotificationLogItem'];
export type NotificationLogPage = S['NotificationLogPage'];
export type NotificationLogDetails = S['NotificationLogDetails'];
export type TestNotificationResult = S['TestNotificationResult'];
export type CategorySettings = S['MyCategorySettings'];

/** F-010 slice D: society notification settings (N13, N14), my notification settings (N6, N7), test message (N10), log (N15, N16). */

function need<T>(data: T | undefined): T {
  if (data === undefined || data === null) throw new Error('Empty response');
  return data;
}

export async function getSocietyNotificationSettings(client: HspClient): Promise<SocietyNotificationSettings> {
  const { data } = await client.GET('/api/v1/notification-settings');
  return need(data);
}

export async function saveSocietyNotificationSettings(
  client: HspClient,
  input: SocietyNotificationSettingsInput,
): Promise<SocietyNotificationSettings> {
  const { data } = await client.PUT('/api/v1/notification-settings', { body: input });
  return need(data);
}

export async function getMyNotificationSettings(client: HspClient): Promise<MyNotificationSettings> {
  const { data } = await client.GET('/api/v1/me/notification-settings');
  return need(data);
}

/** N7: changes the switches of the logged-in person (the server takes the person from the login). */
export async function saveMyNotificationSettings(
  client: HspClient,
  input: MyNotificationSettingsInput,
): Promise<MyNotificationSettings> {
  const { data } = await client.PUT('/api/v1/me/notification-settings', { body: input });
  return need(data);
}

/**
 * N10: sends a test message to the logged-in person. The answer comes before the message is sent (B-046): a Channel without a result yet
 * is SENDING. Errors: RATE_LIMITED, NOTIFICATIONS_BUSY.
 */
export async function sendTestNotification(client: HspClient): Promise<TestNotificationResult> {
  const { data } = await client.POST('/api/v1/me/test-notification');
  return need(data);
}

/** What became of my test message, per Channel "Sent" or "Not sent" with the reason; the server knows it for one hour. */
export async function getTestNotification(client: HspClient, id: string): Promise<TestNotificationResult> {
  const { data } = await client.GET('/api/v1/me/test-notification/{id}', { params: { path: { id } } });
  return need(data);
}

export const isTestSending = (result: TestNotificationResult | undefined): boolean =>
  result?.results.some((r) => r.status === 'SENDING') ?? false;

export interface NotificationLogFilters {
  page?: number;
  size?: number;
  type?: string;
  category?: string;
  status?: string;
  flatId?: string;
  /** IST dates, YYYY-MM-DD, both included. */
  from?: string;
  to?: string;
  /** Part of the Recipient's name (at most 50 characters). */
  search?: string;
}

/** N15: the notification log of the society (Society Admin, Treasurer). Empty filters are left out of the request. */
export async function listNotificationLog(
  client: HspClient,
  f: NotificationLogFilters = {},
): Promise<NotificationLogPage> {
  const query = Object.fromEntries(Object.entries(f).filter(([, v]) => v !== '' && v !== undefined));
  const { data } = await client.GET('/api/v1/notifications', { params: { query: query as never } });
  return need(data);
}

/** N16: one log row with the texts as sent. */
export async function getNotificationLogItem(client: HspClient, id: string): Promise<NotificationLogDetails> {
  const { data } = await client.GET('/api/v1/notifications/{id}', { params: { path: { id } } });
  return need(data);
}
