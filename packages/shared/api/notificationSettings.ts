import type { HspClient } from './client';
import type { components } from './schema';

type S = components['schemas'];
export type SocietyNotificationSettings = S['SocietyNotificationSettingsView'];
export type SocietyNotificationSettingsInput = S['SocietyNotificationSettingsUpdate'];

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
