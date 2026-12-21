import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { HspClient } from '../client';
import {
  getSocietyNotificationSettings,
  saveSocietyNotificationSettings,
  type SocietyNotificationSettingsInput,
} from '../notificationSettings';

export const societyNotificationSettingsKey = ['notification-settings', 'society'] as const;

export const useSocietyNotificationSettings = (client: HspClient) =>
  useQuery({ queryKey: societyNotificationSettingsKey, queryFn: () => getSocietyNotificationSettings(client) });

export function useSaveSocietyNotificationSettings(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: SocietyNotificationSettingsInput) => saveSocietyNotificationSettings(client, input),
    onSuccess: (saved) => queryClient.setQueryData(societyNotificationSettingsKey, saved),
  });
}
