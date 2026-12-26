import { formatDateOnly, formatDateTime } from '../format/date';
import { formatInr } from '../format/money';
import {
  COUNTED_STATUSES,
  EXPENSE_FILE_LIMITS,
  EXPENSE_LIMITS,
  expenseDateLimits,
  expenseSearch,
} from '../validation/expenses';
import type { HspClient } from './client';
import { ApiError, describeError, fieldErrorKeys, type Translate } from './errors';
import { download, exportPeriodError, multipart, type DownloadedFile } from './files';
import type { components } from './schema';

type S = components['schemas'];
export type ExpenseInput = S['ExpenseForm'];
export type ExpenseListItem = S['ExpenseListItem'];
export type ExpensePage = S['ExpensePage'];
export type ExpenseDetails = S['ExpenseDetails'];
export type ExpenseFile = S['ExpenseFileView'];
export type ExpenseSummary = S['ExpenseSummary'];
export type UploadedExpenseFile = S['UploadedExpenseFile'];
export type ExpenseSettings = S['ExpenseSettingsView'];

/** Expenses of the society for Admin and Treasurer (F-007). Every call goes through the shared client. */

function need<T>(data: T | undefined): T {
  if (data === undefined || data === null) throw new Error('Empty response');
  return data;
}

/** The value of the status filter for "Recorded or Approved": what the summary counts (AC-7.4). */
export const COUNTED_FILTER = 'COUNTED';

export interface ExpenseFilters {
  page?: number;
  size?: number;
  sort?: string;
  /** `yyyy-MM`; empty: all months. */
  month?: string;
  /** `2026-27` (F-012 AC-10.3); not together with `month`. */
  financialYear?: string;
  category?: string;
  /** One status, or `COUNTED_FILTER`. */
  status?: string;
  /** As typed; not sent while it is too short (`expenseSearch`). */
  search?: string;
}

const given = ({ status, search, ...rest }: ExpenseFilters) =>
  Object.fromEntries(
    Object.entries({
      ...rest,
      status: status === COUNTED_FILTER ? COUNTED_STATUSES : status,
      search: expenseSearch(search ?? '') ?? '',
    }).filter(([, v]) => v !== undefined && v !== ''),
  );

export async function listExpenses(client: HspClient, filters: ExpenseFilters = {}): Promise<ExpensePage> {
  const { data } = await client.GET('/api/v1/expenses', { params: { query: given(filters) as never } });
  return need(data);
}

/** The whole list with these filters in this order as Excel (F-012 E10); it needs a month or a financial year. */
export async function downloadExpensesExport(
  client: HspClient,
  filters: Omit<ExpenseFilters, 'page' | 'size'>,
): Promise<DownloadedFile> {
  if (!filters.month && !filters.financialYear) throw exportPeriodError('MISSING');
  const { data, response } = await client.GET('/api/v1/expenses/export', {
    params: { query: { ...given(filters), format: 'xlsx' } as never },
    parseAs: 'blob',
  });
  return download(response, data as Blob | undefined, 'HSP-expenses.xlsx');
}

export async function getExpense(client: HspClient, id: string): Promise<ExpenseDetails> {
  const { data } = await client.GET('/api/v1/expenses/{id}', { params: { path: { id } } });
  return need(data);
}

/** Enters an expense once: the same `key` with the same content gives the same expense (AC-1.7). */
export async function createExpense(client: HspClient, key: string, form: ExpenseInput): Promise<ExpenseDetails> {
  const { data } = await client.POST('/api/v1/expenses', {
    params: { header: { 'Idempotency-Key': key } },
    body: form,
  });
  return need(data);
}

/** `version` is the one the person saw: a change by somebody else in between is refused (AC-4.7). */
export async function changeExpense(
  client: HspClient,
  id: string,
  version: number,
  form: ExpenseInput,
): Promise<ExpenseDetails> {
  const { data } = await client.PUT('/api/v1/expenses/{id}', { params: { path: { id } }, body: { ...form, version } });
  return need(data);
}

export async function cancelExpense(
  client: HspClient,
  id: string,
  input: S['ExpenseReasonRequest'],
): Promise<ExpenseDetails> {
  const { data } = await client.POST('/api/v1/expenses/{id}/cancel', { params: { path: { id } }, body: input });
  return need(data);
}

/** What a person decides about an expense that waits, and the version he saw: a later change is never approved unseen (AC-6.4). */
export type ExpenseDecision =
  { version: number; decision: 'approve' } | { version: number; decision: 'reject'; reason: string };

export async function decideExpense(client: HspClient, id: string, d: ExpenseDecision): Promise<ExpenseDetails> {
  const params = { path: { id } };
  const { data } =
    d.decision === 'approve'
      ? await client.POST('/api/v1/expenses/{id}/approve', { params, body: { version: d.version } })
      : await client.POST('/api/v1/expenses/{id}/reject', { params, body: { version: d.version, reason: d.reason } });
  return need(data);
}

export async function getExpenseSummary(client: HspClient, month: string): Promise<ExpenseSummary> {
  const { data } = await client.GET('/api/v1/expense-summary', { params: { query: { month } } });
  return need(data);
}

/** "Expenses need approval by a second person" (US-5); `version` is absent while nobody has saved it. */
export async function getExpenseSettings(client: HspClient): Promise<ExpenseSettings> {
  const { data } = await client.GET('/api/v1/expense-settings');
  return need(data);
}

export async function saveExpenseSettings(
  client: HspClient,
  input: S['ExpenseSettingsUpdate'],
): Promise<ExpenseSettings> {
  const { data } = await client.PUT('/api/v1/expense-settings', { body: input });
  return need(data);
}

/** Sends one bill file; it belongs to nothing until an expense is saved with its id. Its name stays on the device (AC-2.5). */
export async function uploadExpenseFile(client: HspClient, file: Blob): Promise<UploadedExpenseFile> {
  const { data } = await client.POST('/api/v1/expense-files', {
    body: { file: '' } as never,
    bodySerializer: multipart({ file }, 'file'),
  });
  return need(data);
}

/** Takes back an own upload that no expense uses. */
export async function discardExpenseFile(client: HspClient, fileId: string): Promise<void> {
  await client.DELETE('/api/v1/expense-files/{fileId}', { params: { path: { fileId } } });
}

/** A bill file of an expense, under the name the server made for it. */
export async function downloadExpenseFile(client: HspClient, id: string, fileId: string): Promise<DownloadedFile> {
  const { data, response } = await client.GET('/api/v1/expenses/{id}/files/{fileId}', {
    params: { path: { id, fileId } },
    parseAs: 'blob',
  });
  return download(response, data as Blob | undefined, 'expense-file');
}

/** One labelled value of the details (S-47); an empty field shows as a dash, so every field of the form is there (AC-3.4). */
export interface ExpenseRow {
  key: string;
  label: string;
  value: string;
}

export function expenseDetailRows(e: ExpenseDetails, t: Translate): ExpenseRow[] {
  const row = (key: string, field: string, value: string | undefined) => ({
    key,
    label: t(`expenses.fields.${field}`) as string,
    value: value || '–',
  });
  return [
    row('amount', 'amount', formatInr(e.amount)),
    row('status', 'status', t(`expenses.status.${e.status}`)),
    row('date', 'expenseDate', formatDateOnly(e.expenseDate)),
    row('category', 'category', t(`expenses.category.${e.category}`)),
    row('vendor', 'vendor', e.vendor),
    row('description', 'description', e.description),
    row('billNumber', 'billNumber', e.billNumber),
    row('paymentMode', 'paymentMode', e.paymentMode && t(`payments.mode.${e.paymentMode}`)),
    row('paymentReference', 'paymentReference', e.paymentReference),
  ];
}

/** Who did what and when, with the reasons (AC-3.4); only the steps that happened. */
export function expenseHistoryRows(e: ExpenseDetails, t: Translate): ExpenseRow[] {
  const row = (key: string, value: string) => ({ key, label: t(`expenses.details.${key}`) as string, value });
  const step = (key: string, by: string | undefined, at: string | undefined) =>
    at ? [row(key, [by, formatDateTime(at)].filter(Boolean).join(', '))] : [];
  const reason = (key: string, value: string | undefined) => (value ? [row(key, value)] : []);
  return [
    ...step('entered', e.enteredBy, e.enteredAt),
    ...step('changed', e.changedBy, e.changedAt),
    ...step('sent', e.sentBy, e.sentAt),
    ...step('approved', e.approvedBy, e.approvedAt),
    ...step('rejected', e.rejectedBy, e.rejectedAt),
    ...reason('rejectReason', e.rejectReason),
    ...step('cancelled', e.cancelledBy, e.cancelledAt),
    ...reason('cancelReason', e.cancelReason),
  ];
}

/** The text of an error of an expense. "Changed by someone else" (AC-4.7) and "already approved" (AC-6.5) have their own words here. */
export function describeExpenseError(error: unknown, t: Translate): string {
  if (error instanceof ApiError && error.code === 'CONCURRENT_MODIFICATION') return t('expenses.changedMeanwhile');
  if (error instanceof ApiError && error.code === 'EXPENSE_NOT_WAITING')
    return t(`expenses.already.${String(error.details.expenseStatus)}`, { defaultValue: describeError(error, t) });
  return describeError(error, t);
}

/** The field errors of a refused save as `{ field: messageKey }`, the same shape as `checkExpense`. */
export const expenseFieldErrors = fieldErrorKeys;

/** The text of a message key of the expense form, with the limits it names. */
export function expenseFieldText(key: string, t: Translate, today: string): string {
  if (key === 'validation.dateRange') {
    const { min, max } = expenseDateLimits(today);
    return t(key, { min: formatDateOnly(min), max: formatDateOnly(max) });
  }
  if (key === 'validation.amountRange')
    return t(key, { min: formatInr(EXPENSE_LIMITS.amountMin), max: formatInr(EXPENSE_LIMITS.amountMax) });
  if (key === 'validation.fileCount') return t('files.problem.TOO_MANY', { max: EXPENSE_FILE_LIMITS.maxFiles });
  return t(key, { defaultValue: t('validation.invalid') });
}

/**
 * Why this person cannot change the expense, as an error code with a text; null when he can. The server says only that he cannot
 * (`allowed.change`), in the order status, age, Sender.
 */
export function changeRefusal(expense: ExpenseDetails, today: string): string | null {
  if (expense.allowed.change) return null;
  if (expense.status === 'APPROVED') return 'EXPENSE_APPROVED_LOCKED';
  if (expense.status === 'CANCELLED') return 'EXPENSE_CANCELLED';
  if (expense.expenseDate < expenseDateLimits(today).min) return 'EXPENSE_TOO_OLD';
  return 'EXPENSE_SENDER_ONLY';
}
