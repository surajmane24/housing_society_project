import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { HspClient } from '../client';
import {
  getFlatAccount,
  getPayment,
  listPayments,
  previewPayment,
  recordPayment,
  reversePayment,
  type PaymentCreate,
  type PaymentFilters,
  type PaymentReverseInput,
} from '../payments';
import { retryWhenRefusedForAMoment } from '../retry';

export const paymentsKey = ['payments'] as const;
export const accountsKey = ['flat-accounts'] as const;

/**
 * Every money change refreshes payments, accounts, bills (status and totals) and My bills, and the bank statements: a reversed payment opens its line
 * again (F-012.1).
 */
export function useAfterMoneyChange() {
  const queryClient = useQueryClient();
  return () => {
    void queryClient.invalidateQueries({ queryKey: paymentsKey });
    void queryClient.invalidateQueries({ queryKey: accountsKey });
    void queryClient.invalidateQueries({ queryKey: ['billing', 'bills'] });
    void queryClient.invalidateQueries({ queryKey: ['billing', 'my-bills'] });
    void queryClient.invalidateQueries({ queryKey: ['billing', 'charges'] });
    void queryClient.invalidateQueries({ queryKey: ['bank-statements'] });
  };
}

export const usePayments = (client: HspClient, filters: PaymentFilters) =>
  useQuery({
    queryKey: [...paymentsKey, 'list', filters],
    queryFn: () => listPayments(client, filters),
    placeholderData: keepPreviousData,
  });

export const usePayment = (client: HspClient, id: string, enabled = true) =>
  useQuery({ queryKey: [...paymentsKey, 'one', id], queryFn: () => getPayment(client, id), enabled });

export const useFlatAccount = (client: HspClient, flatId: string) =>
  useQuery({ queryKey: [...accountsKey, flatId], queryFn: () => getFlatAccount(client, flatId) });

/** The allocation preview of the form; the caller asks only for a valid amount and drops answers that are no longer current. */
export const usePaymentPreview = (client: HspClient, flatId: string, amount: string, enabled: boolean) =>
  useQuery({
    queryKey: [...paymentsKey, 'preview', flatId, amount],
    queryFn: () => previewPayment(client, flatId, amount),
    enabled,
    placeholderData: keepPreviousData,
    retry: retryWhenRefusedForAMoment,
  });

export function useRecordPayment(client: HspClient) {
  const after = useAfterMoneyChange();
  return useMutation({
    mutationFn: (v: { key: string; input: PaymentCreate }) => recordPayment(client, v.key, v.input),
    onSuccess: after,
  });
}

export function useReversePayment(client: HspClient) {
  const after = useAfterMoneyChange();
  return useMutation({
    mutationFn: (v: { id: string; input: PaymentReverseInput }) => reversePayment(client, v.id, v.input),
    onSuccess: after,
  });
}
