import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { HspClient } from '../client';
import { ApiError } from '../errors';
import { retryWhenRefusedForAMoment } from '../retry';
import {
  bringLineBack,
  changeStatementLine,
  chooseLineFlats,
  countOpenLines,
  createBankAccount,
  deleteBankAccount,
  deleteRememberedPayer,
  deleteStatement,
  forgetLineFlats,
  getPaymentOrigin,
  getRecordRun,
  getRecordSummary,
  getStatement,
  listBankAccounts,
  listRememberedPayers,
  listStatementLines,
  listStatements,
  matchStatement,
  nextRecordStep,
  previewStatement,
  previewStatementRows,
  saveStatement,
  setLineAside,
  startRecordRun,
  updateBankAccount,
  type BankAccountChange,
  type BankAccountInput,
  type PayerFilters,
  type RecordRunInput,
  type RecordSummary,
  type SetAsideInput,
  type StatementFile,
  type StatementFilters,
  type StatementFlatShare,
  type StatementLayout,
  type StatementLineChange,
  type StatementLineFilters,
  type StatementRawRow,
  type StatementSave,
} from '../statements';
import { useAfterMoneyChange } from './payments';

/** Everything of the bank statements: the accounts, the statements with their lines, the open lines of the menu, the payers. */
export const statementsKey = ['bank-statements'] as const;
const accountsKey = [...statementsKey, 'accounts'] as const;
const payersKey = [...statementsKey, 'payers'] as const;
const listKey = [...statementsKey, 'list'] as const;
const linesKey = [...statementsKey, 'lines'] as const;
const openLinesKey = [...statementsKey, 'open-count'] as const;
/** The number in the menu is asked again at most once a minute by itself (design 7). */
export const OPEN_LINES_REFETCH_MS = 60_000;

/** A change of an account or a statement can change any of the others. */
function useStatementChange<V, R>(mutationFn: (v: V) => Promise<R>, keys: readonly (readonly unknown[])[]) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn,
    onSuccess: () => {
      for (const queryKey of keys) void queryClient.invalidateQueries({ queryKey });
    },
  });
}

export const useBankAccounts = (client: HspClient, enabled = true) =>
  useQuery({ queryKey: accountsKey, queryFn: () => listBankAccounts(client), enabled });

/** The name of an account stands on its statements too. */
const ACCOUNT_CHANGES = [accountsKey, listKey];
export const useCreateBankAccount = (client: HspClient) =>
  useStatementChange((input: BankAccountInput) => createBankAccount(client, input), ACCOUNT_CHANGES);
export const useUpdateBankAccount = (client: HspClient) =>
  useStatementChange(
    (v: { id: string; input: BankAccountChange }) => updateBankAccount(client, v.id, v.input),
    ACCOUNT_CHANGES,
  );
export const useDeleteBankAccount = (client: HspClient) =>
  useStatementChange(
    (v: { id: string; version: number }) => deleteBankAccount(client, v.id, v.version),
    ACCOUNT_CHANGES,
  );

export const useStatements = (client: HspClient, filters: StatementFilters) =>
  useQuery({
    queryKey: [...listKey, filters],
    queryFn: () => listStatements(client, filters),
    placeholderData: keepPreviousData,
  });
/** One statement with its numbers as they are now. */
export const useStatement = (client: HspClient, id: string, enabled = true) =>
  useQuery({ queryKey: [...listKey, 'one', id], queryFn: () => getStatement(client, id), enabled });
export const useDeleteStatement = (client: HspClient) =>
  useStatementChange((v: { id: string; version: number }) => deleteStatement(client, v.id, v.version), [statementsKey]);
/** The lines that nobody has dealt with yet, for the menu (AC-10.4). */
export const useOpenStatementLines = (client: HspClient, enabled: boolean) =>
  useQuery({
    queryKey: openLinesKey,
    queryFn: () => countOpenLines(client),
    enabled,
    refetchInterval: OPEN_LINES_REFETCH_MS,
    staleTime: OPEN_LINES_REFETCH_MS,
  });

export const usePreviewStatement = (client: HspClient) =>
  useMutation({ mutationFn: (v: StatementFile) => previewStatement(client, v) });

/** The first rows with the chosen columns. Nothing is kept: the answer holds texts of the bank. */
export const useStatementRows = (
  client: HspClient,
  fileHash: string,
  layout: StatementLayout,
  rows: readonly StatementRawRow[],
  enabled: boolean,
) =>
  useQuery({
    queryKey: [...statementsKey, 'preview-rows', fileHash, layout],
    queryFn: () => previewStatementRows(client, layout, rows),
    enabled,
    placeholderData: keepPreviousData,
    retry: retryWhenRefusedForAMoment,
    gcTime: 0,
  });
export const useSaveStatement = (client: HspClient) =>
  useStatementChange(
    (v: { key: string; input: StatementSave }) => saveStatement(client, v.key, v.input),
    [statementsKey],
  );

/** What HSP thinks of the open lines now; a press of a person or the opening of the screen starts it, never a timer. */
export const useMatchStatement = (client: HspClient) =>
  useStatementChange((id: string) => matchStatement(client, id), [listKey, linesKey, openLinesKey]);
export const useStatementLines = (client: HspClient, id: string, filters: StatementLineFilters, enabled = true) =>
  useQuery({
    queryKey: [...linesKey, id, filters],
    queryFn: () => listStatementLines(client, id, filters),
    enabled,
    placeholderData: keepPreviousData,
  });

/** One change of one line. Lines with the same reference can change with it, so all lines are read again. */
export type LineAction =
  | { kind: 'change'; input: StatementLineChange }
  | { kind: 'flats'; version: number; parts: StatementFlatShare[] }
  | { kind: 'forget-flats'; version: number }
  | { kind: 'set-aside'; input: SetAsideInput }
  | { kind: 'bring-back'; version: number };
export function useLineAction(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, action }: { id: string; action: LineAction }) => {
      switch (action.kind) {
        case 'change':
          return changeStatementLine(client, id, action.input);
        case 'flats':
          return chooseLineFlats(client, id, action.version, action.parts);
        case 'forget-flats':
          return forgetLineFlats(client, id, action.version);
        case 'set-aside':
          return setLineAside(client, id, action.input);
        case 'bring-back':
          return bringLineBack(client, id, action.version);
      }
    },
    // also after a refusal: what the screen shows may be older than what somebody else did
    onSettled: () => {
      for (const queryKey of [listKey, linesKey, openLinesKey]) void queryClient.invalidateQueries({ queryKey });
    },
  });
}
/** After these refusals the line on the screen is old: the person looks at it again before he decides. */
export const isLineChanged = (error: unknown) =>
  error instanceof ApiError && ['CONCURRENT_MODIFICATION', 'LINE_NOT_OPEN'].includes(error.code);

export const useRecordSummary = (client: HspClient) =>
  useMutation({ mutationFn: (id: string) => getRecordSummary(client, id) });
export const useStartRecordRun = (client: HspClient) =>
  useMutation({
    mutationFn: (v: { id: string; key: string; input: RecordRunInput }) => startRecordRun(client, v.id, v.key, v.input),
  });
/** One step of a run. The screen asks for the next one; after the last one, or when the run stopped, it calls `useAfterRecordRun`. */
export const useNextRecordStep = (client: HspClient) =>
  useMutation({ mutationFn: (runId: string) => nextRecordStep(client, runId) });
/** The run as its lines are now, without another step (E23). */
export const useRecordRunNow = (client: HspClient) =>
  useMutation({ mutationFn: (runId: string) => getRecordRun(client, runId) });
/** The new figures in a refusal of the start, when the ready lines are not those of the confirmation any more; null for any other error. */
export function changedSummary(error: unknown): RecordSummary | null {
  const summary = error instanceof ApiError && error.code === 'STATEMENT_SELECTION_CHANGED' && error.details.summary;
  return summary && typeof summary === 'object' ? (summary as RecordSummary) : null;
}
/** Payments, accounts, bills and everything of the statements are read again, the number in the menu too. */
export const useAfterRecordRun = useAfterMoneyChange;

/** Where a payment came from; null for a payment that was typed by hand. */
export const usePaymentOrigin = (client: HspClient, paymentId: string, enabled: boolean) =>
  useQuery({
    queryKey: [...statementsKey, 'origin', paymentId],
    queryFn: async () => {
      try {
        return await getPaymentOrigin(client, paymentId);
      } catch (error) {
        if (error instanceof ApiError && error.status === 404) return null;
        throw error;
      }
    },
    enabled,
  });

export const useRememberedPayers = (client: HspClient, filters: PayerFilters) =>
  useQuery({
    queryKey: [...payersKey, filters],
    queryFn: () => listRememberedPayers(client, filters),
    placeholderData: keepPreviousData,
  });
export const useDeleteRememberedPayer = (client: HspClient) =>
  useStatementChange(
    (v: { id: string; version: number }) => deleteRememberedPayer(client, v.id, v.version),
    [payersKey],
  );
