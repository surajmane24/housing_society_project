import type { HspClient } from './client';
import type { components } from './schema';

type S = components['schemas'];
export type PaymentCreate = S['PaymentCreate'];
export type PaymentMode = PaymentCreate['mode'];
export type PaymentPreview = S['PaymentPreview'];
export type PaymentResult = S['PaymentResult'];
export type PaymentDetails = S['PaymentDetails'];
export type PaymentPage = S['PaymentPage'];
export type PaymentListItem = S['PaymentListItem'];
export type PaymentReverseInput = S['PaymentReverseRequest'];
export type DueAllocation = S['DueAllocation'];
export type FlatAccount = S['FlatAccount'];
export type OpenDue = S['OpenDue'];
export type LateFeeHint = S['LateFeeHint'];

/** Payments and flat accounts (F-005). Every call goes through the shared client. */

function need<T>(data: T | undefined): T {
  if (data === undefined || data === null) throw new Error('Empty response');
  return data;
}

export interface PaymentFilters {
  page?: number;
  size?: number;
  sort?: string;
  flatId?: string;
  wingId?: string;
  mode?: string;
  /** `RECORDED` or `REVERSED` (empty: all). */
  status?: string;
  receivedFrom?: string;
  receivedTo?: string;
  search?: string;
}

export async function previewPayment(client: HspClient, flatId: string, amount: string): Promise<PaymentPreview> {
  const { data } = await client.POST('/api/v1/payments/preview', { body: { flatId, amount } });
  return need(data);
}

/** Saves a payment once: the same `key` with the same content gives the same payment (design D-3). */
export async function recordPayment(client: HspClient, key: string, input: PaymentCreate): Promise<PaymentResult> {
  const { data } = await client.POST('/api/v1/payments', {
    params: { header: { 'Idempotency-Key': key } },
    body: input,
  });
  return need(data);
}

export async function listPayments(client: HspClient, filters: PaymentFilters = {}): Promise<PaymentPage> {
  const query = Object.fromEntries(Object.entries(filters).filter(([, v]) => v !== undefined && v !== ''));
  const { data } = await client.GET('/api/v1/payments', { params: { query: query as never } });
  return need(data);
}

export async function getPayment(client: HspClient, id: string): Promise<PaymentDetails> {
  const { data } = await client.GET('/api/v1/payments/{id}', { params: { path: { id } } });
  return need(data);
}

export async function reversePayment(
  client: HspClient,
  id: string,
  input: PaymentReverseInput,
): Promise<PaymentDetails> {
  const { data } = await client.POST('/api/v1/payments/{id}/reverse', { params: { path: { id } }, body: input });
  return need(data);
}

export async function getFlatAccount(client: HspClient, flatId: string): Promise<FlatAccount> {
  const { data } = await client.GET('/api/v1/flat-accounts/{flatId}', { params: { path: { flatId } } });
  return need(data);
}
