import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { HspClient } from '../client';
import { inboxKey } from './notifications';
import {
  getMyNotificationSettings,
  getNotificationLogItem,
  listNotificationLog,
  type NotificationLogFilters,
  getSocietyNotificationSettings,
  saveMyNotificationSettings,
  sendTestNotification,
  type MyNotificationSettingsInput,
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

export const myNotificationSettingsKey = ['notification-settings', 'me'] as const;

export const useMyNotificationSettings = (client: HspClient) =>
  useQuery({ queryKey: myNotificationSettingsKey, queryFn: () => getMyNotificationSettings(client) });

export function useUpdateMyNotificationSettings(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: MyNotificationSettingsInput) => saveMyNotificationSettings(client, input),
    onSuccess: (saved) => queryClient.setQueryData(myNotificationSettingsKey, saved),
  });
}

/** The test message arrives in my inbox, so the inbox and the unread count are read again. */
export function useSendTestNotification(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: () => sendTestNotification(client),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: inboxKey }),
  });
}

export const notificationLogKey = ['notification-log'] as const;

export const useNotificationLog = (client: HspClient, filters: NotificationLogFilters) =>
  useQuery({
    queryKey: [...notificationLogKey, 'list', filters],
    queryFn: () => listNotificationLog(client, filters),
    placeholderData: keepPreviousData,
  });

export const useNotificationLogItem = (client: HspClient, id: string) =>
  useQuery({ queryKey: [...notificationLogKey, 'item', id], queryFn: () => getNotificationLogItem(client, id) });
