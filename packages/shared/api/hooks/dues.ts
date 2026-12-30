import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { HspClient } from '../client';
import {
  getMyDues,
  getMyPayment,
  getOpeningBalances,
  listMyPayments,
  listDues,
  saveOpeningBalances,
  waiveLateFee,
  getFlatReminderPreview,
  previewBulkReminders,
  sendBulkReminders,
  sendFlatReminder,
  type ReminderFilters,
  type DuesFilters,
  type OpeningBalancesInput,
} from '../dues';
import { retryWhenRefusedForAMoment } from '../retry';
import { useAfterMoneyChange } from './payments';

export const duesKey = ['dues'] as const;
export const openingKey = ['opening-balances'] as const;

export const useDues = (client: HspClient, filters: DuesFilters) =>
  useQuery({
    queryKey: [...duesKey, 'list', filters],
    queryFn: () => listDues(client, filters),
    placeholderData: keepPreviousData,
  });

export const myDuesKey = ['my-dues'] as const;

export const useMyDues = (client: HspClient) => useQuery({ queryKey: myDuesKey, queryFn: () => getMyDues(client) });

export const useMyPayments = (client: HspClient, filters: { page?: number; size?: number; flatId?: string } = {}) =>
  useQuery({
    queryKey: [...myDuesKey, 'payments', filters],
    queryFn: () => listMyPayments(client, filters),
    placeholderData: keepPreviousData,
  });

export const useMyPayment = (client: HspClient, id: string, enabled = true) =>
  useQuery({ queryKey: [...myDuesKey, 'payment', id], queryFn: () => getMyPayment(client, id), enabled });

export const useOpeningBalances = (client: HspClient) =>
  useQuery({ queryKey: openingKey, queryFn: () => getOpeningBalances(client) });

/** Dues lists, accounts, bills and the opening balances all change together. */
export function useAfterLedgerChange() {
  const queryClient = useQueryClient();
  const money = useAfterMoneyChange();
  return () => {
    money();
    void queryClient.invalidateQueries({ queryKey: duesKey });
    void queryClient.invalidateQueries({ queryKey: openingKey });
    void queryClient.invalidateQueries({ queryKey: ['billing'] });
  };
}

export function useSaveOpeningBalances(client: HspClient) {
  const after = useAfterLedgerChange();
  return useMutation({
    mutationFn: (input: OpeningBalancesInput) => saveOpeningBalances(client, input),
    onSuccess: after,
  });
}

export function useWaiveLateFee(client: HspClient) {
  const after = useAfterLedgerChange();
  return useMutation({
    mutationFn: (v: { billId: string; reason: string }) => waiveLateFee(client, v.billId, v.reason),
    onSuccess: after,
  });
}

// ---- F-010: dues reminders (S-40, S-41) ----

export const reminderKey = ['dues-reminder'] as const;

export const useFlatReminderPreview = (client: HspClient, flatId: string, enabled = true) =>
  useQuery({
    queryKey: [...reminderKey, 'flat', flatId],
    queryFn: () => getFlatReminderPreview(client, flatId),
    enabled,
  });

export const useBulkReminderPreview = (client: HspClient, filters: ReminderFilters, enabled = true) =>
  useQuery({
    queryKey: [...reminderKey, 'bulk', filters],
    queryFn: () => previewBulkReminders(client, filters),
    enabled,
    retry: retryWhenRefusedForAMoment,
  });

/** After a reminder: the previews and the flat accounts ("Last reminder") change. */
function useAfterReminder() {
  const queryClient = useQueryClient();
  return () => {
    void queryClient.invalidateQueries({ queryKey: reminderKey });
    void queryClient.invalidateQueries({ queryKey: ['flat-accounts'] });
  };
}

export function useSendFlatReminder(client: HspClient) {
  const after = useAfterReminder();
  return useMutation({
    mutationFn: (v: { flatId: string; requestKey: string }) => sendFlatReminder(client, v.flatId, v.requestKey),
    onSuccess: after,
  });
}

export function useSendBulkReminders(client: HspClient) {
  const after = useAfterReminder();
  return useMutation({
    mutationFn: (v: { filters: ReminderFilters; requestKey: string }) =>
      sendBulkReminders(client, v.filters, v.requestKey),
    onSuccess: after,
  });
}
