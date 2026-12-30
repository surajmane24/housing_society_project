import { describe, expect, it } from 'vitest';
import {
  billingSettingsSchema,
  checkLateFee,
  checkOpeningRow,
  cancelMonthSchema,
  chargeHeadSchema,
  checkRate,
  newRateSchema,
  parseRate,
} from './billing';
import { reasonSchema } from './reason';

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
    expect(reasonSchema.safeParse({ reason: 'abcd' }).success).toBe(false);
    expect(reasonSchema.safeParse({ reason: 'Wrong owner name' }).success).toBe(true);
    expect(reasonSchema.safeParse({ reason: 'x'.repeat(201) }).success).toBe(false);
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

describe('checkLateFee (AC-10.x)', () => {
  it('accepts off, and the edges of both methods', () => {
    expect(checkLateFee({ lateMethod: 'OFF' })).toEqual({});
    expect(checkLateFee({ lateMethod: 'SIMPLE_INTEREST', lateRate: '0.01', lateGrace: '0' })).toEqual({});
    expect(checkLateFee({ lateMethod: 'SIMPLE_INTEREST', lateRate: '21', lateGrace: '30' })).toEqual({});
    expect(checkLateFee({ lateMethod: 'FIXED_AMOUNT', lateAmount: '1.00', lateGrace: '5' })).toEqual({});
    expect(checkLateFee({ lateMethod: 'FIXED_AMOUNT', lateAmount: '5000', lateGrace: '5' })).toEqual({});
  });
  it('refuses values outside the limits', () => {
    for (const r of ['0', '0.00', '21.01', '1.234', '-1', 'x', '', '1e1', '1E1']) {
      expect(checkLateFee({ lateMethod: 'SIMPLE_INTEREST', lateRate: r, lateGrace: '0' }).lateRate).toBe(
        'validation.lateFeeRate',
      );
    }
    for (const a of ['0.99', '5000.01', '', 'abc', '1e3']) {
      expect(checkLateFee({ lateMethod: 'FIXED_AMOUNT', lateAmount: a, lateGrace: '0' }).lateAmount).toBe(
        'validation.lateFeeAmount',
      );
    }
    for (const g of ['31', '-1', '', '1.5']) {
      expect(checkLateFee({ lateMethod: 'SIMPLE_INTEREST', lateRate: '12', lateGrace: g }).lateGrace).toBe(
        'validation.lateFeeGrace',
      );
    }
  });
});

describe('checkOpeningRow (AC-8.x)', () => {
  it('accepts dues or advance, or neither', () => {
    expect(checkOpeningRow({ owes: '1500.00', advance: '' })).toEqual({});
    expect(checkOpeningRow({ owes: '', advance: '200' })).toEqual({});
    expect(checkOpeningRow({})).toEqual({});
    expect(checkOpeningRow({ owes: '9999999.99' })).toEqual({});
  });
  it('refuses both, three decimals and too large', () => {
    expect(checkOpeningRow({ owes: '1', advance: '2' }).both).toBe('opening.both');
    expect(checkOpeningRow({ owes: '1.001' }).owes).toBe('validation.money');
    expect(checkOpeningRow({ advance: '10000000' }).advance).toBe('validation.money');
  });
});

describe('no scientific notation in any money or rate field (F-005 BUG-2, BR-7)', () => {
  it('refuses 1e2 and 1E2 in charge rates and opening balances', () => {
    for (const v of ['1e2', '1E2']) {
      expect(checkRate('FIXED_PER_FLAT', { residentialRate: v }).residentialRate).toBeDefined();
      expect(checkOpeningRow({ owes: v, advance: '' }).owes).toBe('validation.money');
      expect(checkOpeningRow({ owes: '', advance: v }).advance).toBe('validation.money');
    }
  });
});
