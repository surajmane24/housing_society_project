import { formatDateOnly } from '../format/date';
import { ONE_TIME_RATE_MAX, ONE_TIME_RATE_MIN, type OneTimeMethod } from '../validation/charges';
import type { HspClient } from './client';
import { ApiError, describeError, type Translate } from './errors';
import type { components } from './schema';

type S = components['schemas'];
export type ChargeDefaults = S['ChargeDefaults'];
export type OneTimeChargeInput = S['OneTimeChargeForm'];
export type ChargePreview = S['ChargePreview'];
export type OneTimeChargeListItem = S['OneTimeChargeListItem'];
export type OneTimeChargePage = S['PageResponseOneTimeChargeListItem'];
export type OneTimeChargeDetails = S['OneTimeChargeDetails'];
export type CancelChargeInput = S['CancelChargeRequest'];

/** One-time charges for the committee (F-006). Every call goes through the shared client. */

function need<T>(data: T | undefined): T {
  if (data === undefined || data === null) throw new Error('Empty response');
  return data;
}

export async function getChargeDefaults(client: HspClient): Promise<ChargeDefaults> {
  const { data } = await client.GET('/api/v1/one-time-charges/defaults');
  return need(data);
}

/** What each flat would pay. Nothing is saved (AC-1.2). */
export async function previewCharge(client: HspClient, input: OneTimeChargeInput): Promise<ChargePreview> {
  const { data } = await client.POST('/api/v1/one-time-charges/preview', { body: input });
  return need(data);
}

/** Issues a charge once: the same `key` with the same content gives the same charge (AC-2.4). `previewToken` says which preview was confirmed (AC-2.6). */
export async function issueCharge(
  client: HspClient,
  key: string,
  charge: OneTimeChargeInput,
  previewToken: string,
): Promise<OneTimeChargeDetails> {
  const { data } = await client.POST('/api/v1/one-time-charges', {
    params: { header: { 'Idempotency-Key': key } },
    body: { charge, previewToken },
  });
  return need(data);
}

export interface ChargeFilters {
  page?: number;
  size?: number;
  sort?: string;
  /** `REPAIRS`, `EVENT`, `FINE` or `OTHER` (empty: all). */
  category?: string;
  chargeDateFrom?: string;
  chargeDateTo?: string;
  /** Part of the title. */
  search?: string;
}

export async function listCharges(client: HspClient, filters: ChargeFilters = {}): Promise<OneTimeChargePage> {
  const query = Object.fromEntries(Object.entries(filters).filter(([, v]) => v !== undefined && v !== ''));
  const { data } = await client.GET('/api/v1/one-time-charges', { params: { query: query as never } });
  return need(data);
}

export async function getCharge(client: HspClient, id: string): Promise<OneTimeChargeDetails> {
  const { data } = await client.GET('/api/v1/one-time-charges/{id}', { params: { path: { id } } });
  return need(data);
}

export async function cancelCharge(
  client: HspClient,
  id: string,
  input: CancelChargeInput,
): Promise<OneTimeChargeDetails> {
  const { data } = await client.POST('/api/v1/one-time-charges/{id}/cancel', { params: { path: { id } }, body: input });
  return need(data);
}

/** The text of a message key of the charge form, with the limits it names (rate, due date). */
export function chargeFieldText(
  key: string,
  t: Translate,
  limits: { method: OneTimeMethod; min: string; max: string },
): string {
  if (key === 'validation.rateRange')
    return t(key, { min: ONE_TIME_RATE_MIN, max: ONE_TIME_RATE_MAX[limits.method] }) as string;
  if (key === 'validation.dateRange')
    return t(key, { min: formatDateOnly(limits.min), max: formatDateOnly(limits.max) }) as string;
  return t(key) as string;
}

/**
 * The field errors of a failed preview or issue call as `{ field: messageKey }`. The issue call nests the form, so its fields arrive as
 * `charge.title`; the form knows them without the prefix.
 */
export function chargeFieldErrors(error: unknown): Record<string, string> {
  if (!(error instanceof ApiError)) return {};
  return Object.fromEntries(error.fieldErrors.map((f) => [f.field.replace(/^charge\./, ''), f.messageKey]));
}

/** The text of a refused "Cancel whole charge": a bill was cancelled meanwhile, so the number typed is not the number of live bills any more. */
export function describeCancelChargeError(error: unknown, t: Translate): string {
  if (error instanceof ApiError && error.fieldErrors.some((f) => f.messageKey === 'validation.confirmBills'))
    return t('billing.charges.details.countChanged') as string;
  return describeError(error, t);
}
