import type { HspClient } from './client';
import type { components } from './schema';

type S = components['schemas'];
export type SocietyNotificationSettings = S['SocietyNotificationSettingsView'];
export type SocietyNotificationSettingsInput = S['SocietyNotificationSettingsUpdate'];
export type MyNotificationSettings = S['MyNotificationSettings'];
export type MyNotificationSettingsInput = S['MyNotificationSettingsUpdate'];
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

/** N10: sends a test message to the logged-in person; the answer says per Channel "Sent" or "Not sent" with the reason. */
export async function sendTestNotification(client: HspClient): Promise<TestNotificationResult> {
  const { data } = await client.POST('/api/v1/me/test-notification');
  return need(data);
}
