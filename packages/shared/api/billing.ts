import type { HspClient } from './client';
import { ApiError, describeError, type Translate } from './errors';
import type { components } from './schema';

type S = components['schemas'];
export type BillingSettings = S['BillingSettingsView'];
export type BillingSettingsInput = S['BillingSettingsUpdate'];
export type ChargeHeadCreate = S['ChargeHeadCreate'];
export type ChargeHeadUpdate = S['ChargeHeadUpdate'];
export type ChargeHeadDetails = S['ChargeHeadDetails'];
export type ChargeHeadListItem = S['ChargeHeadListItem'];
export type ChargeHeadPage = S['PageResponseChargeHeadListItem'];
export type NewRateInput = S['NewRateRequest'];
export type HeadFlatsInput = S['HeadFlatsUpdate'];
export type HeadFlatsView = S['HeadFlatsView'];
export type BillPreview = S['BillPreview'];
export type BillRunDetails = S['BillRunDetails'];
export type BillRunPage = S['PageResponseBillRunListItem'];
export type BillPage = S['BillPage'];
export type BillListItem = S['BillListItem'];
export type BillDetails = S['BillDetails'];
export type MyBillPage = S['MyBillPage'];
export type CancelMonthResult = S['CancelMonthResult'];

/** Billing: settings, charge heads, runs, bills and My bills (F-004). Every call goes through the shared client. */

function need<T>(data: T | undefined): T {
  if (data === undefined || data === null) throw new Error('Empty response');
  return data;
}

export async function getBillingSettings(client: HspClient): Promise<BillingSettings> {
  const { data } = await client.GET('/api/v1/billing-settings');
  return need(data);
}

export async function saveBillingSettings(client: HspClient, input: BillingSettingsInput): Promise<BillingSettings> {
  const { data } = await client.PUT('/api/v1/billing-settings', { body: input });
  return need(data);
}

export async function listChargeHeads(client: HspClient, active?: boolean): Promise<ChargeHeadPage> {
  const { data } = await client.GET('/api/v1/charge-heads', {
    params: { query: { size: 100, ...(active === undefined ? {} : { active }) } },
  });
  return need(data);
}

export async function getChargeHead(client: HspClient, id: string): Promise<ChargeHeadDetails> {
  const { data } = await client.GET('/api/v1/charge-heads/{id}', { params: { path: { id } } });
  return need(data);
}

export async function createChargeHead(client: HspClient, input: ChargeHeadCreate): Promise<ChargeHeadDetails> {
  const { data } = await client.POST('/api/v1/charge-heads', { body: input });
  return need(data);
}

export async function updateChargeHead(
  client: HspClient,
  id: string,
  input: ChargeHeadUpdate,
): Promise<ChargeHeadDetails> {
  const { data } = await client.PUT('/api/v1/charge-heads/{id}', { params: { path: { id } }, body: input });
  return need(data);
}

export async function setChargeHeadActive(
  client: HspClient,
  id: string,
  version: number,
  active: boolean,
): Promise<ChargeHeadDetails> {
  const path = active ? '/api/v1/charge-heads/{id}/activate' : '/api/v1/charge-heads/{id}/deactivate';
  const { data } = await client.POST(path, { params: { path: { id } }, body: { version } });
  return need(data);
}

export async function deleteChargeHead(client: HspClient, id: string, version: number): Promise<void> {
  await client.DELETE('/api/v1/charge-heads/{id}', { params: { path: { id }, query: { version } } });
}

export async function addChargeRate(client: HspClient, id: string, input: NewRateInput): Promise<ChargeHeadDetails> {
  const { data } = await client.POST('/api/v1/charge-heads/{id}/rates', { params: { path: { id } }, body: input });
  return need(data);
}

export async function removeChargeRate(
  client: HspClient,
  id: string,
  rateId: string,
  version: number,
): Promise<ChargeHeadDetails> {
  const { data } = await client.DELETE('/api/v1/charge-heads/{id}/rates/{rateId}', {
    params: { path: { id, rateId }, query: { version } },
  });
  return need(data);
}

export async function getChargeHeadFlats(client: HspClient, id: string): Promise<HeadFlatsView> {
  const { data } = await client.GET('/api/v1/charge-heads/{id}/flats', { params: { path: { id } } });
  return need(data);
}

export async function saveChargeHeadFlats(
  client: HspClient,
  id: string,
  input: HeadFlatsInput,
): Promise<HeadFlatsView> {
  const { data } = await client.PUT('/api/v1/charge-heads/{id}/flats', { params: { path: { id } }, body: input });
  return need(data);
}

export async function previewBills(client: HspClient, month: string): Promise<BillPreview> {
  const { data } = await client.GET('/api/v1/bill-runs/preview', { params: { query: { month } } });
  return need(data);
}

export async function generateBills(client: HspClient, month: string): Promise<BillRunDetails> {
  const { data } = await client.POST('/api/v1/bill-runs', { body: { month } });
  return need(data);
}

export async function listBillRuns(
  client: HspClient,
  filters: { page?: number; size?: number; month?: string; status?: 'DONE' | 'FAILED' } = {},
): Promise<BillRunPage> {
  const { data } = await client.GET('/api/v1/bill-runs', { params: { query: { ...filters } } });
  return need(data);
}

export async function getBillRun(client: HspClient, id: string): Promise<BillRunDetails> {
  const { data } = await client.GET('/api/v1/bill-runs/{id}', { params: { path: { id } } });
  return need(data);
}

export interface BillFilters {
  page?: number;
  size?: number;
  sort?: string;
  /** The billing month; one-time bills have none. */
  month?: string;
  /** First and last bill date, both included (F-012 AC-4.3). */
  billDateFrom?: string;
  billDateTo?: string;
  wingId?: string;
  flatId?: string;
  /** `MONTHLY` or `ONE_TIME` (empty: both). */
  kind?: string;
  /** Only the bills of this one-time charge (F-006). */
  chargeId?: string;
  /** `ISSUED` or `CANCELLED` (empty: all). */
  status?: string;
  /** `UNPAID`, `PARTLY_PAID` or `PAID` (empty: all). */
  paymentStatus?: string;
  /** `true`: only the bills that are overdue (BR-6); empty: no filter. */
  overdue?: string;
  search?: string;
}

export async function listBills(client: HspClient, filters: BillFilters = {}): Promise<BillPage> {
  const query = Object.fromEntries(Object.entries(filters).filter(([, v]) => v !== undefined && v !== ''));
  const { data } = await client.GET('/api/v1/bills', { params: { query: query as never } });
  return need(data);
}

export async function getBill(client: HspClient, id: string): Promise<BillDetails> {
  const { data } = await client.GET('/api/v1/bills/{id}', { params: { path: { id } } });
  return need(data);
}

export async function cancelBill(
  client: HspClient,
  id: string,
  input: { reason: string; version: number },
): Promise<BillDetails> {
  const { data } = await client.POST('/api/v1/bills/{id}/cancel', { params: { path: { id } }, body: input });
  return need(data);
}

export async function cancelBillMonth(
  client: HspClient,
  input: { month: string; confirmMonth: string; reason: string },
): Promise<CancelMonthResult> {
  const { data } = await client.POST('/api/v1/bills/cancel-month', { body: input });
  return need(data);
}

export async function listMyBills(
  client: HspClient,
  filters: { page?: number; size?: number; flatId?: string } = {},
): Promise<MyBillPage> {
  const query = Object.fromEntries(Object.entries(filters).filter(([, v]) => v !== undefined && v !== ''));
  const { data } = await client.GET('/api/v1/my-bills', { params: { query } });
  return need(data);
}

export async function getMyBill(client: HspClient, id: string): Promise<BillDetails> {
  const { data } = await client.GET('/api/v1/my-bills/{id}', { params: { path: { id } } });
  return need(data);
}

/**
 * The text of a failed billing call: a failed run says why (`billing.failure.<code>`, with the flat that broke it), a one-time charge
 * that could not be issued says so and why; every other error goes through {@link describeError}.
 */
export function describeBillingError(error: unknown, t: Translate): string {
  if (error instanceof ApiError && error.code === 'BILL_RUN_FAILED' && typeof error.details.failureCode === 'string') {
    return t(`billing.failure.${error.details.failureCode}`, {
      flat: String(error.details.flatLabel ?? ''),
      defaultValue: describeError(error, t),
    });
  }
  if (error instanceof ApiError && error.code === 'CHARGE_ISSUE_FAILED' && error.details.failureCode) {
    return [
      describeError(error, t),
      t(`billing.failure.${String(error.details.failureCode)}`, { defaultValue: '' }) as string,
    ]
      .filter(Boolean)
      .join(' ');
  }
  return describeError(error, t);
}
