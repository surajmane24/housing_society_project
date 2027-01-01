import type { HspClient } from './client';
import { IMPORT_MAX_BYTES, multipart } from './files';
import type { components } from './schema';

type S = components['schemas'];
export type BankAccount = S['BankAccountItem'];
export type BankAccountInput = S['BankAccountCreate'];
export type BankAccountChange = S['BankAccountUpdate'];
export type StatementLayout = S['StatementLayout'];
export type StatementColumns = S['Columns'];
export type StatementPreview = S['StatementPreview'];
export type StatementWarning = S['StatementWarning'];
export type StatementReadLine = S['ReadLine'];
export type StatementRawRow = S['RawRow'];
export type BankStatement = S['Statement'];
export type BankStatementPage = S['StatementPage'];
export type StatementGap = S['StatementGap'];
export type StatementCounts = S['StatementCounts'];
export type StatementLine = S['StatementLineItem'];
export type StatementLinePage = S['PageResponseStatementLineItem'];
export type StatementLineState = StatementLine['state'];
export type StatementLineChange = S['LineChangeRequest'];
export type StatementFlatShare = S['FlatShare'];
export type SetAsideInput = S['SetAsideRequest'];
export type RecordSummary = S['RecordSummary'];
export type RecordRunInput = S['RecordRunRequest'];
export type RecordRun = S['RecordRun'];
export type RecordLineResult = S['LineResult'];
export type PaymentOrigin = S['PaymentOrigin'];
export type RememberedPayer = S['RememberedPayerItem'];
export type RememberedPayerPage = S['PageResponseRememberedPayerItem'];

/**
 * Bank statements (F-012.1). All of it needs `PAYMENTS_MANAGE`, and only the web app uses it. A text of the bank (`text`, `bankText`, `payerName`, `upiId`,
 * `payer`, a heading) is shown as plain text and never put into an address, a page title or a message of the console. Which flat a line is for is decided by
 * the server alone.
 */

/** The parts of the list of lines, in the order of the screen. */
export const STATEMENT_TABS = ['MATCHED', 'CHECK', 'NO_MATCH', 'DONE', 'SET_ASIDE'] as const;
export type StatementTab = (typeof STATEMENT_TABS)[number];
export const SET_ASIDE_REASONS: readonly SetAsideInput['reason'][] = [
  'INTEREST',
  'CASH_OR_CHEQUE_RECORDED',
  'PAYMENT_GATEWAY',
  'OTHER_INCOME',
  'ALREADY_RECORDED',
  'OTHER',
];
/** The longest text that E12 and E24 search for. */
export const STATEMENT_SEARCH_MAX = 40;

function need<T>(data: T | undefined): T {
  if (data === undefined || data === null) throw new Error('Empty response');
  return data;
}
const given = (filters: object) =>
  Object.fromEntries(Object.entries(filters).filter(([, v]) => v !== undefined && v !== '')) as never;
const byId = (id: string) => ({ params: { path: { id } } });

/** At most 20, those in use first. */
export async function listBankAccounts(client: HspClient): Promise<BankAccount[]> {
  const { data } = await client.GET('/api/v1/bank-accounts');
  return need(data).items;
}
export async function createBankAccount(client: HspClient, input: BankAccountInput): Promise<BankAccount> {
  const { data } = await client.POST('/api/v1/bank-accounts', { body: input });
  return need(data);
}
export async function updateBankAccount(client: HspClient, id: string, input: BankAccountChange): Promise<BankAccount> {
  const { data } = await client.PUT('/api/v1/bank-accounts/{id}', { ...byId(id), body: input });
  return need(data);
}
export async function deleteBankAccount(client: HspClient, id: string, version: number): Promise<void> {
  await client.DELETE('/api/v1/bank-accounts/{id}', { params: { path: { id }, query: { version } } });
}

/**
 * Why a chosen file is not sent; null when it is fine. The kind of a file is decided by the server from its content, never by its name, so the name is not
 * looked at here.
 */
export function statementFileProblem(file: { size: number }): 'empty' | 'tooLarge' | null {
  if (file.size <= 0) return 'empty';
  return file.size > IMPORT_MAX_BYTES ? 'tooLarge' : null;
}

export interface StatementFile {
  bankAccountId: string;
  file: File;
  /** The columns a person chose; without them the server finds them itself. */
  layout?: StatementLayout | undefined;
}

/** The values beside the file go as fields of the form, not in the address (design 4.2); the contract names them as parameters, and the server reads both. */
const inTheForm = { params: {} as never, body: { file: '' } as never };

/** How HSP reads the file; nothing is stored (E5). */
export async function previewStatement(
  client: HspClient,
  { bankAccountId, file, layout }: StatementFile,
): Promise<StatementPreview> {
  const { data } = await client.POST('/api/v1/bank-statements/preview', {
    ...inTheForm,
    bodySerializer: multipart({ file, bankAccountId, ...(layout ? { layout: JSON.stringify(layout) } : {}) }),
  });
  return need(data);
}

/** The first rows of a file again, with other columns; the file is not sent for it (E6). */
export async function previewStatementRows(
  client: HspClient,
  layout: StatementLayout,
  rows: readonly StatementRawRow[],
): Promise<StatementReadLine[]> {
  const { data } = await client.POST('/api/v1/bank-statements/preview-rows', {
    body: { layout, rows: rows.map(({ cells }) => ({ cells })) },
  });
  return need(data).lines;
}

export interface StatementSave extends StatementFile {
  layout: StatementLayout;
  /** The hash of the preview: another file than the one that was looked at is refused. */
  fileHash: string;
  accountDigitsConfirmed: boolean;
}

/** Stores the new lines with money in (E7). The same `key` with the same content gives the same statement. */
export async function saveStatement(client: HspClient, key: string, v: StatementSave): Promise<BankStatement> {
  const { data } = await client.POST('/api/v1/bank-statements', {
    ...inTheForm,
    params: { header: { 'Idempotency-Key': key } } as never,
    bodySerializer: multipart({
      file: v.file,
      bankAccountId: v.bankAccountId,
      fileHash: v.fileHash,
      layout: JSON.stringify(v.layout),
      accountDigitsConfirmed: String(v.accountDigitsConfirmed),
    }),
  });
  return need(data);
}

export interface StatementFilters {
  page?: number;
  size?: number;
  bankAccountId?: string;
}
export async function listStatements(client: HspClient, filters: StatementFilters = {}): Promise<BankStatementPage> {
  const { data } = await client.GET('/api/v1/bank-statements', { params: { query: given(filters) } });
  return need(data);
}
export async function getStatement(client: HspClient, id: string): Promise<BankStatement> {
  const { data } = await client.GET('/api/v1/bank-statements/{id}', byId(id));
  return need(data);
}
export async function deleteStatement(client: HspClient, id: string, version: number): Promise<void> {
  await client.DELETE('/api/v1/bank-statements/{id}', { params: { path: { id }, query: { version } } });
}
/** The number in the menu (E13). */
export async function countOpenLines(client: HspClient): Promise<number> {
  const { data } = await client.GET('/api/v1/bank-statements/open-count');
  return need(data).openLines;
}
/** Matches the open lines again (E11); the statement screen calls it once when it opens, before it reads the lines. */
export async function matchStatement(client: HspClient, id: string): Promise<BankStatement> {
  const { data } = await client.POST('/api/v1/bank-statements/{id}/match', byId(id));
  return need(data);
}

export interface StatementLineFilters {
  tab: StatementTab;
  page?: number;
  size?: number;
  sort?: string;
  search?: string;
}
export async function listStatementLines(
  client: HspClient,
  id: string,
  filters: StatementLineFilters,
): Promise<StatementLinePage> {
  const { data } = await client.GET('/api/v1/bank-statements/{id}/lines', {
    params: { path: { id }, query: given(filters) },
  });
  return need(data);
}

/** What a person types for a line: a field that is left out stays, an empty text takes back what was typed (E15). */
export async function changeStatementLine(
  client: HspClient,
  id: string,
  input: StatementLineChange,
): Promise<StatementLine> {
  const { data } = await client.PATCH('/api/v1/bank-statement-lines/{id}', { ...byId(id), body: input });
  return need(data);
}
/** One flat is a choice, 2 to 10 are a split. */
export async function chooseLineFlats(
  client: HspClient,
  id: string,
  version: number,
  parts: StatementFlatShare[],
): Promise<StatementLine> {
  const { data } = await client.PUT('/api/v1/bank-statement-lines/{id}/flats', {
    ...byId(id),
    body: { version, parts },
  });
  return need(data);
}
export async function forgetLineFlats(client: HspClient, id: string, version: number): Promise<StatementLine> {
  const { data } = await client.DELETE('/api/v1/bank-statement-lines/{id}/flats', {
    params: { path: { id }, query: { version } },
  });
  return need(data);
}
export async function setLineAside(client: HspClient, id: string, input: SetAsideInput): Promise<StatementLine> {
  const { data } = await client.POST('/api/v1/bank-statement-lines/{id}/set-aside', { ...byId(id), body: input });
  return need(data);
}
export async function bringLineBack(client: HspClient, id: string, version: number): Promise<StatementLine> {
  const { data } = await client.POST('/api/v1/bank-statement-lines/{id}/bring-back', {
    ...byId(id),
    body: { version },
  });
  return need(data);
}

/** The figures of the confirmation (E20); `stamp` goes back with the press. */
export async function getRecordSummary(client: HspClient, id: string): Promise<RecordSummary> {
  const { data } = await client.GET('/api/v1/bank-statements/{id}/record-summary', byId(id));
  return need(data);
}
export async function startRecordRun(
  client: HspClient,
  id: string,
  key: string,
  input: RecordRunInput,
): Promise<RecordRun> {
  const { data } = await client.POST('/api/v1/bank-statements/{id}/record-runs', {
    params: { path: { id }, header: { 'Idempotency-Key': key } },
    body: input,
  });
  return need(data);
}
/** The next lines of a run (E22). Asking again is always safe. */
export async function nextRecordStep(client: HspClient, runId: string): Promise<RecordRun> {
  const { data } = await client.POST('/api/v1/bank-statement-record-runs/{id}/next', byId(runId));
  return need(data);
}
export async function getRecordRun(client: HspClient, runId: string): Promise<RecordRun> {
  const { data } = await client.GET('/api/v1/bank-statement-record-runs/{id}', byId(runId));
  return need(data);
}
/** The line a payment was recorded from (E19). "Not found" is the normal answer for a payment typed by hand. */
export async function getPaymentOrigin(client: HspClient, paymentId: string): Promise<PaymentOrigin> {
  const { data } = await client.GET('/api/v1/bank-statement-lines/by-payment/{paymentId}', {
    params: { path: { paymentId } },
  });
  return need(data);
}

export interface PayerFilters {
  page?: number;
  size?: number;
  sort?: string;
  search?: string;
  flatId?: string;
}
export async function listRememberedPayers(
  client: HspClient,
  filters: PayerFilters = {},
): Promise<RememberedPayerPage> {
  const { data } = await client.GET('/api/v1/remembered-payers', { params: { query: given(filters) } });
  return need(data);
}
export async function deleteRememberedPayer(client: HspClient, id: string, version: number): Promise<void> {
  await client.DELETE('/api/v1/remembered-payers/{id}', { params: { path: { id }, query: { version } } });
}
