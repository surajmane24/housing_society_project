import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { HspClient } from '../client';
import { inboxKey } from './notifications';
import {
  getMyNotificationSettings,
  getNotificationLogItem,
  listNotificationLog,
  type NotificationLogFilters,
  getSocietyNotificationSettings,
  getTestNotification,
  isTestSending,
  saveMyNotificationSettings,
  sendTestNotification,
  type TestNotificationResult,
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

/** B-046: how often and how long the result of a test message is asked for. */
const TEST_RESULT_EVERY_MS = 2_000;
const TEST_RESULT_WAIT_MS = 60_000;

/** Nobody waits longer: a Channel without a result then counts as "No answer in time". */
const giveUp = (result: TestNotificationResult): TestNotificationResult => ({
  ...result,
  results: result.results.map((r) => (r.status === 'SENDING' ? { ...r, status: 'NOT_SENT', reason: 'TIMEOUT' } : r)),
});

/**
 * Sends a test message and then asks for its result (B-046). `data` is always the newest known result, `isPending` is true until every
 * Channel has one. The message arrives in my inbox, so the inbox and the unread count are read again.
 */
export function useSendTestNotification(client: HspClient) {
  const queryClient = useQueryClient();
  const send = useMutation({
    mutationFn: () => sendTestNotification(client),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: inboxKey }),
  });
  const sent = send.data;
  const result = useQuery({
    queryKey: ['test-notification', sent?.id],
    queryFn: async () => {
      const late = Date.now() - send.submittedAt >= TEST_RESULT_WAIT_MS;
      try {
        const now = await getTestNotification(client, sent!.id);
        return late ? giveUp(now) : now;
      } catch (error) {
        if (!late) throw error;
        return giveUp(sent!);
      }
    },
    enabled: isTestSending(sent),
    refetchInterval: (query) => (isTestSending(query.state.data ?? sent) ? TEST_RESULT_EVERY_MS : false),
  });
  const data = isTestSending(sent) ? (result.data ?? sent) : sent;
  return { mutate: () => send.mutate(), error: send.error, data, isPending: send.isPending || isTestSending(data) };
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
