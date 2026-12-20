import type { HspClient } from './client';
import type { components } from './schema';

type S = components['schemas'];
export type DuesPage = S['DuesPage'];
export type DuesListItem = S['DuesListItem'];
export type OpeningBalances = S['OpeningBalances'];
export type OpeningBalanceRow = S['OpeningBalanceRow'];
export type OpeningBalancesInput = S['OpeningBalancesUpdate'];
export type OpeningBalanceInputRow = S['OpeningBalanceInput'];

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

export async function listDues(client: HspClient, f: DuesFilters = {}): Promise<DuesPage> {
  const query = Object.fromEntries(Object.entries(f).filter(([, v]) => v !== '' && v !== undefined && v !== false));
  const { data } = await client.GET('/api/v1/dues', { params: { query: query as never } });
  return need(data);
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
