import { describe, expect, it } from 'vitest';
import {
  billingSettingsSchema,
  cancelMonthSchema,
  cancelReasonSchema,
  chargeHeadSchema,
  checkRate,
  newRateSchema,
  parseRate,
} from './billing';

const head = {
  name: 'Maintenance',
  description: '',
  method: 'PER_SQFT',
  appliesTo: 'ALL_FLATS',
  displayOrder: '1',
  residentialRate: '2.75',
  commercialRate: '',
  unitRate: '',
} as const;

describe('checkRate', () => {
  it('needs at least one rate for a fixed or per sq.ft head', () => {
    expect(checkRate('FIXED_PER_FLAT', {})).toEqual({ residentialRate: 'validation.rateRequired' });
    expect(checkRate('FIXED_PER_FLAT', { commercialRate: '250' })).toEqual({});
  });
  it('limits each method like the backend', () => {
    expect(checkRate('FIXED_PER_FLAT', { residentialRate: '1000000.00' })).toEqual({});
    expect(checkRate('FIXED_PER_FLAT', { residentialRate: '1000000.01' })).toEqual({
      residentialRate: 'validation.rateRange',
    });
    expect(checkRate('PER_SQFT', { residentialRate: '1000.01' })).toEqual({ residentialRate: 'validation.rateRange' });
    expect(checkRate('PER_UNIT', { unitRate: '100000.01' })).toEqual({ unitRate: 'validation.rateRange' });
    expect(checkRate('PER_SQFT', { residentialRate: '0.00' })).toEqual({ residentialRate: 'validation.rateRange' });
    expect(checkRate('PER_SQFT', { residentialRate: '1.234' })).toEqual({ residentialRate: 'validation.rateRange' });
  });
  it('per unit takes only a unit rate', () => {
    expect(checkRate('PER_UNIT', {})).toEqual({ unitRate: 'validation.rateRequired' });
    expect(checkRate('PER_UNIT', { unitRate: '500', residentialRate: '5' })).toEqual({
      residentialRate: 'validation.rateNotForMethod',
    });
    expect(checkRate('PER_SQFT', { residentialRate: '5', unitRate: '5' })).toEqual({
      unitRate: 'validation.rateNotForMethod',
    });
  });
  it('puts a prefix in front of the field names', () => {
    expect(checkRate('PER_UNIT', {}, 'rate.')).toEqual({ 'rate.unitRate': 'validation.rateRequired' });
  });
  it('turns empty text into none', () => {
    expect(parseRate('  ')).toBeNull();
    expect(parseRate(' 2.5 ')).toBe('2.5');
  });
});

describe('chargeHeadSchema', () => {
  it('accepts a good head', () => {
    expect(chargeHeadSchema.safeParse(head).success).toBe(true);
  });
  it('per unit applies to selected flats only', () => {
    const r = chargeHeadSchema.safeParse({ ...head, method: 'PER_UNIT', residentialRate: '', unitRate: '500' });
    expect(r.success).toBe(false);
    expect(r.error?.issues.map((i) => i.path[0])).toContain('appliesTo');
    expect(
      chargeHeadSchema.safeParse({
        ...head,
        method: 'PER_UNIT',
        appliesTo: 'SELECTED_FLATS',
        residentialRate: '',
        unitRate: '500',
      }).success,
    ).toBe(true);
  });
  it('refuses a name that is too short or has unsafe characters', () => {
    expect(chargeHeadSchema.safeParse({ ...head, name: 'A' }).success).toBe(false);
    expect(chargeHeadSchema.safeParse({ ...head, name: 'Bad‮text' }).success).toBe(false);
  });
});

describe('newRateSchema, settings, cancel reason', () => {
  it('checks the month and the rate', () => {
    expect(
      newRateSchema.safeParse({ method: 'PER_SQFT', effectiveFrom: '2027-01', residentialRate: '3' }).success,
    ).toBe(true);
    expect(
      newRateSchema.safeParse({ method: 'PER_SQFT', effectiveFrom: '2027-13', residentialRate: '3' }).success,
    ).toBe(false);
    expect(newRateSchema.safeParse({ method: 'PER_SQFT', effectiveFrom: '2027-01' }).success).toBe(false);
  });
  it('bill day 1 to 28, due days 0 to 60, note with line breaks', () => {
    const ok = {
      autoBilling: false,
      firstBillingMonth: '2026-12',
      billDay: '1',
      dueDays: '15',
      billNote: 'Pay by UPI\nThank you',
    };
    expect(billingSettingsSchema.safeParse(ok).success).toBe(true);
    expect(billingSettingsSchema.safeParse({ ...ok, billDay: '29' }).success).toBe(false);
    expect(billingSettingsSchema.safeParse({ ...ok, billDay: '0' }).success).toBe(false);
    expect(billingSettingsSchema.safeParse({ ...ok, dueDays: '61' }).success).toBe(false);
    expect(billingSettingsSchema.safeParse({ ...ok, billNote: 'x'.repeat(501) }).success).toBe(false);
    expect(billingSettingsSchema.safeParse({ ...ok, firstBillingMonth: '' }).success).toBe(true);
  });
  it('a reason is 5 to 200 characters', () => {
    expect(cancelReasonSchema.safeParse({ reason: 'abcd' }).success).toBe(false);
    expect(cancelReasonSchema.safeParse({ reason: 'Wrong owner name' }).success).toBe(true);
    expect(cancelReasonSchema.safeParse({ reason: 'x'.repeat(201) }).success).toBe(false);
  });
});

describe('cancelMonthSchema', () => {
  const schema = cancelMonthSchema('December 2026');
  it('needs the month typed as shown, ignoring case', () => {
    expect(schema.safeParse({ reason: 'Wrong rates used', typed: ' december 2026 ' }).success).toBe(true);
    expect(schema.safeParse({ reason: 'Wrong rates used', typed: '2026-12' }).success).toBe(false);
  });
  it('needs a reason of 5 to 200 characters', () => {
    expect(schema.safeParse({ reason: 'abc', typed: 'December 2026' }).success).toBe(false);
  });
});
