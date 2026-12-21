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
  type DuesFilters,
  type OpeningBalancesInput,
} from '../dues';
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
