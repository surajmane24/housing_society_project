import { describe, expect, it } from 'vitest';
import { describeBillingError } from './billing';
import { ApiError } from './errors';

const t = (key: string, o: Record<string, unknown> = {}) =>
  key === 'billing.failure.TOTAL_TOO_LARGE' ? `too large ${o.flat}` : String(o.defaultValue ?? key);

describe('describeBillingError', () => {
  it('a failed run says why and names the flat', () => {
    const e = new ApiError({
      status: 422,
      code: 'BILL_RUN_FAILED',
      message: 'x',
      details: { failureCode: 'TOTAL_TOO_LARGE', flatLabel: 'A-101' },
    });
    expect(describeBillingError(e, t)).toBe('too large A-101');
  });
  it('any other error goes the usual way', () => {
    expect(describeBillingError(new ApiError({ status: 409, code: 'BILLING_BUSY', message: 'busy' }), t)).toBe('busy');
  });
});
