import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { expenseSearch } from '../../validation/expenses';
import type { HspClient } from '../client';
import {
  cancelExpense,
  changeExpense,
  createExpense,
  decideExpense,
  downloadExpenseFile,
  getExpense,
  getExpenseSettings,
  getExpenseSummary,
  listExpenses,
  saveExpenseSettings,
  type ExpenseDecision,
  type ExpenseFilters,
  type ExpenseInput,
} from '../expenses';
import { inboxKey } from './notifications';

export const expensesKey = ['expenses'] as const;

/** Every write changes the list, the details, the summary and maybe an inbox item; a refusal often means that somebody else was faster. */
function useAfterExpenseChange() {
  const queryClient = useQueryClient();
  return () => {
    void queryClient.invalidateQueries({ queryKey: expensesKey });
    void queryClient.invalidateQueries({ queryKey: inboxKey });
  };
}

/** The list is not asked again while the search text is too short to search with. */
export function useExpenses(client: HspClient, filters: ExpenseFilters) {
  const query = { ...filters, search: expenseSearch(filters.search ?? '') ?? '' };
  return useQuery({
    queryKey: [...expensesKey, 'list', query],
    queryFn: () => listExpenses(client, query),
    placeholderData: keepPreviousData,
  });
}

export const useExpense = (client: HspClient, id: string) =>
  useQuery({ queryKey: [...expensesKey, 'one', id], queryFn: () => getExpense(client, id) });

/** Always asked again when the screen opens: there is no stored figure that can go stale (AC-7.8). */
export const useExpenseSummary = (client: HspClient, month: string) =>
  useQuery({
    queryKey: [...expensesKey, 'summary', month],
    queryFn: () => getExpenseSummary(client, month),
  });

export const expenseSettingsKey = [...expensesKey, 'settings'] as const;

export const useExpenseSettings = (client: HspClient) =>
  useQuery({ queryKey: expenseSettingsKey, queryFn: () => getExpenseSettings(client) });

/** After a refusal too the present value is read again: somebody else may have switched it. */
export function useSaveExpenseSettings(client: HspClient) {
  const queryClient = useQueryClient();
  const after = useAfterExpenseChange();
  return useMutation({
    mutationFn: (input: { approvalRequired: boolean; version?: number }) => saveExpenseSettings(client, input),
    onSuccess: (saved) => queryClient.setQueryData(expenseSettingsKey, saved),
    onSettled: after,
  });
}

/** Enters a new expense (`key`), or changes one (`id` and the `version` the person saw). */
export function useSaveExpense(client: HspClient) {
  const after = useAfterExpenseChange();
  return useMutation({
    mutationFn: (v: { form: ExpenseInput } & ({ key: string } | { id: string; version: number })) =>
      'key' in v ? createExpense(client, v.key, v.form) : changeExpense(client, v.id, v.version, v.form),
    onSettled: after,
  });
}

export function useCancelExpense(client: HspClient, id: string) {
  const after = useAfterExpenseChange();
  return useMutation({
    mutationFn: (input: { version: number; reason: string }) => cancelExpense(client, id, input),
    onSettled: after,
  });
}

/** Approve or reject (US-6). After a refusal too everything is read again, so the person sees what the expense is now. */
export function useDecideExpense(client: HspClient, id: string) {
  const after = useAfterExpenseChange();
  return useMutation({ mutationFn: (d: ExpenseDecision) => decideExpense(client, id, d), onSettled: after });
}

/** "Download" of a bill file; the screen saves or shares it. */
export const useDownloadExpenseFile = (client: HspClient, id: string) =>
  useMutation({ mutationFn: (fileId: string) => downloadExpenseFile(client, id, fileId) });
