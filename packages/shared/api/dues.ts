import type { HspClient } from './client';
import { download, type DownloadedFile, type ExportFileFormat } from './files';
import type { components } from './schema';

type S = components['schemas'];
export type DuesPage = S['DuesPage'];
export type DuesListItem = S['DuesListItem'];
export type MyDues = S['MyDues'];
export type MyFlatDues = S['MyFlatDues'];
export type MyPaymentPage = S['MyPaymentPage'];
export type OpeningBalances = S['OpeningBalances'];
export type OpeningBalanceRow = S['OpeningBalanceRow'];
export type OpeningBalancesInput = S['OpeningBalancesUpdate'];
export type OpeningBalanceInputRow = S['OpeningBalanceInput'];
export type FlatReminderPreview = S['FlatReminderPreview'];
export type ReminderRecipient = S['ReminderRecipient'];
export type ReminderSent = S['ReminderSent'];
export type BulkReminderPreview = S['BulkReminderPreview'];
export type BulkReminderResult = S['BulkReminderResult'];

/** Pending dues, opening balances and the late-fee waiver (F-005 slice B). Every call goes through the shared client. */

function need<T>(data: T | undefined): T {
  if (data === undefined || data === null) throw new Error('Empty response');
  return data;
}

export interface DuesFilters {
  page?: number;
  size?: number;
  sort?: string;
  /** `DUES` or `ADVANCE` (empty: dues). */
  view?: string;
  wingId?: string;
  overdueOnly?: boolean | string;
  /** `D1_30`, `D31_60`, `D61_90` or `OVER_90`. */
  band?: string;
  search?: string;
}

const given = (f: DuesFilters) =>
  Object.fromEntries(Object.entries(f).filter(([, v]) => v !== '' && v !== undefined && v !== false));

export async function listDues(client: HspClient, f: DuesFilters = {}): Promise<DuesPage> {
  const { data } = await client.GET('/api/v1/dues', { params: { query: given(f) as never } });
  return need(data);
}

/** The whole list with these filters in this order as Excel or PDF (F-012 E8). */
export async function downloadDuesExport(
  client: HspClient,
  filters: Omit<DuesFilters, 'page' | 'size'>,
  format: ExportFileFormat,
): Promise<DownloadedFile> {
  const { data, response } = await client.GET('/api/v1/dues/export', {
    params: { query: { ...given(filters), format } as never },
    parseAs: 'blob',
  });
  return download(response, data as Blob | undefined, `HSP-dues.${format}`);
}

export async function getOpeningBalances(client: HspClient): Promise<OpeningBalances> {
  const { data } = await client.GET('/api/v1/opening-balances');
  return need(data);
}

export async function saveOpeningBalances(client: HspClient, input: OpeningBalancesInput): Promise<OpeningBalances> {
  const { data } = await client.PUT('/api/v1/opening-balances', { body: input });
  return need(data);
}

export async function waiveLateFee(client: HspClient, billId: string, reason: string) {
  const { data } = await client.POST('/api/v1/bills/{id}/waive-late-fee', {
    params: { path: { id: billId } },
    body: { reason },
  });
  return need(data);
}

/** My dues: one entry for each of my flats (F-005 E16). */
export async function getMyDues(client: HspClient): Promise<MyDues> {
  const { data } = await client.GET('/api/v1/my-dues');
  return need(data);
}

/** My payments, newest first (E17); the server limits them to what I may see. */
export async function listMyPayments(
  client: HspClient,
  filters: { page?: number; size?: number; flatId?: string } = {},
): Promise<MyPaymentPage> {
  const query = Object.fromEntries(Object.entries(filters).filter(([, v]) => v !== '' && v !== undefined));
  const { data } = await client.GET('/api/v1/my-payments', { params: { query: query as never } });
  return need(data);
}

export async function getMyPayment(client: HspClient, id: string) {
  const { data } = await client.GET('/api/v1/my-payments/{id}', { params: { path: { id } } });
  return need(data);
}

// ---- F-010 E1 to E4: dues reminders sent through HSP (US-14, US-15) ----

/** The filters of the dues list a bulk reminder works on (the view is always dues). */
export interface ReminderFilters {
  wingId?: string;
  overdueOnly?: boolean;
  band?: string;
  search?: string;
}

function reminderBody(f: ReminderFilters) {
  return {
    wingId: f.wingId || undefined,
    overdueOnly: f.overdueOnly || undefined,
    band: (f.band || undefined) as S['BulkReminderFilter']['band'],
    search: f.search?.trim() || undefined,
  };
}

/** E1: who will get the reminder of one flat, on which channels, the English text and whether it can be sent now. */
export async function getFlatReminderPreview(client: HspClient, flatId: string): Promise<FlatReminderPreview> {
  const { data } = await client.GET('/api/v1/flat-accounts/{flatId}/reminder', { params: { path: { flatId } } });
  return need(data);
}

/** E2: sends it; the same request key again gives the same answer and no second reminder. */
export async function sendFlatReminder(client: HspClient, flatId: string, requestKey: string): Promise<ReminderSent> {
  const { data } = await client.POST('/api/v1/flat-accounts/{flatId}/reminder', {
    params: { path: { flatId } },
    body: { requestKey },
  });
  return need(data);
}

/** E3: counts for "Send reminders" on the dues list. */
export async function previewBulkReminders(client: HspClient, f: ReminderFilters): Promise<BulkReminderPreview> {
  const { data } = await client.POST('/api/v1/dues/reminders/preview', { body: reminderBody(f) });
  return need(data);
}

/** E4: reminds every flat of the list that may get one; the same request key again reminds nobody twice. */
export async function sendBulkReminders(
  client: HspClient,
  f: ReminderFilters,
  requestKey: string,
): Promise<BulkReminderResult> {
  const { data } = await client.POST('/api/v1/dues/reminders', { body: { ...reminderBody(f), requestKey } });
  return need(data);
}
