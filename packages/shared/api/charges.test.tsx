// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { createI18n } from '../i18n';
import { describeBillingError } from './billing';
import { chargeFieldErrors, chargeFieldText, describeCancelChargeError } from './charges';
import { createHspClient } from './client';
import { ApiError } from './errors';
import {
  useCancelCharge,
  useCharge,
  useChargeDefaults,
  useCharges,
  useIssueCharge,
  usePreviewCharge,
} from './hooks/charges';

const { t } = createI18n('en');
const fail = (code: string, details: Record<string, unknown> = {}, fields: [string, string][] = []) =>
  new ApiError({
    status: 409,
    code,
    message: 'from the server',
    details,
    fieldErrors: fields.map(([field, messageKey]) => ({ field, messageKey, message: '' })),
  });
const charge = {
  title: 'Lift repair',
  category: 'REPAIRS',
  method: 'FIXED_PER_FLAT',
  rate: '1000.00',
  appliesTo: 'ALL_FLATS',
  dueDate: '2027-01-07',
} as const;

function setup(status = 200, body: unknown = { id: 'c1' }) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const invalidated: string[] = [];
  const original = queryClient.invalidateQueries.bind(queryClient);
  queryClient.invalidateQueries = ((f: { queryKey: unknown[] }) => {
    invalidated.push(f.queryKey.join('/'));
    return original(f);
  }) as never;
  const fetch = vi.fn<(request: Request) => Promise<Response>>(
    async () => new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } }),
  );
  const client = createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
  const request = () => fetch.mock.calls.at(-1)![0];
  return { client, wrapper, request, invalidated };
}

describe('hooks of one-time charges (F-006 design 6.1)', () => {
  it('issue sends the key as Idempotency-Key with the token of the preview, and refreshes bills, dues, accounts and charges', async () => {
    const s = setup(201);
    const { result } = renderHook(() => useIssueCharge(s.client), { wrapper: s.wrapper });
    await result.current.mutateAsync({ key: 'k-1', charge, previewToken: 'a'.repeat(64) });
    expect(new URL(s.request().url).pathname).toBe('/api/v1/one-time-charges');
    expect(s.request().headers.get('Idempotency-Key')).toBe('k-1');
    expect(s.invalidated).toEqual(
      expect.arrayContaining([
        'billing/bills',
        'billing/my-bills',
        'billing/charges',
        'payments',
        'flat-accounts',
        'dues',
      ]),
    );
  });

  it('a refused cancel asks for the charge again, so the number of live bills is current', async () => {
    const s = setup(400, { status: 400, code: 'VALIDATION_FAILED' });
    const { result } = renderHook(() => useCancelCharge(s.client, 'c1'), { wrapper: s.wrapper });
    await expect(result.current.mutateAsync({ reason: 'Wrong amount', confirmLiveBills: 4 })).rejects.toThrow();
    expect(new URL(s.request().url).pathname).toBe('/api/v1/one-time-charges/c1/cancel');
    expect(s.invalidated).toEqual(['billing/charges/one/c1']);
  });

  it('reads: defaults, preview, list without empty filters, one charge', async () => {
    const s = setup();
    const url = () => s.request().url.replace('http://x/api/v1/one-time-charges', '');
    const d = renderHook(() => useChargeDefaults(s.client), { wrapper: s.wrapper });
    await waitFor(() => expect(d.result.current.isSuccess).toBe(true));
    expect(url()).toBe('/defaults');
    const p = renderHook(() => usePreviewCharge(s.client), { wrapper: s.wrapper });
    await p.result.current.mutateAsync(charge);
    expect(url()).toBe('/preview');
    const l = renderHook(() => useCharges(s.client, { category: 'FINE', search: '' }), { wrapper: s.wrapper });
    await waitFor(() => expect(l.result.current.isSuccess).toBe(true));
    expect(url()).toBe('?category=FINE');
    const c = renderHook(() => useCharge(s.client, 'c1'), { wrapper: s.wrapper });
    await waitFor(() => expect(c.result.current.isSuccess).toBe(true));
    expect(url()).toBe('/c1');
  });
});

describe('texts of refused calls', () => {
  it('the fields of the issue call lose their prefix; those of the preview have none', () => {
    const fields: [string, string][] = [
      ['charge.title', 'validation.size'],
      ['rate', 'validation.money'],
    ];
    expect(chargeFieldErrors(fail('VALIDATION_FAILED', {}, fields))).toEqual({
      title: 'validation.size',
      rate: 'validation.money',
    });
    expect(chargeFieldErrors(new Error('x'))).toEqual({});
  });

  it('a limit is named in the text of the field', () => {
    const limits = { method: 'PER_SQFT', min: '2026-12-23', max: '2027-02-21' } as const;
    expect(chargeFieldText('validation.rateRange', t, limits)).toBe('Enter a rate from 0.01 to 1000.00');
    expect(chargeFieldText('validation.dateRange', t, limits)).toBe('Choose a date from 23-Dec-2026 to 21-Feb-2027');
    expect(chargeFieldText('validation.required', t, limits)).toBe('This field is required');
  });

  it('the five error codes have their text (design 3.5)', () => {
    expect(describeBillingError(fail('CHARGE_PREVIEW_STALE'), t)).toBe('The flats changed. Please preview again.');
    expect(describeBillingError(fail('CHARGE_AMOUNT_OUT_OF_RANGE', { flatLabel: 'A-101', amount: '1.00' }), t)).toBe(
      'The amount for flat A-101 is outside ₹0.01 to ₹99,99,999.99.',
    );
    expect(describeBillingError(fail('CHARGE_ISSUE_FAILED', { failureCode: 'BILL_NUMBER_LIMIT' }), t)).toBe(
      'The charge could not be issued. Nothing was saved. The bill numbers of this year are used up.',
    );
    expect(describeBillingError(fail('CHARGE_ALREADY_ISSUED', { chargeId: 'c1' }), t)).toBe(
      'This form was already used for another charge.',
    );
    expect(describeCancelChargeError(fail('CHARGE_ALREADY_CANCELLED'), t)).toBe(
      'This charge has no bill left to cancel.',
    );
  });

  it('a number of bills that is no longer right says so', () => {
    const e = fail('VALIDATION_FAILED', {}, [['confirmLiveBills', 'validation.confirmBills']]);
    expect(describeCancelChargeError(e, t)).toBe('The number of live bills changed. Check it and type it again.');
  });
});
