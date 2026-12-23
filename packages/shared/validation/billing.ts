import { z } from './zod';
import { isSafeText, startsWithLetterOrDigit } from './text';

/** The same limits as the backend `ChargeRules` (design 3.3). */
export const CHARGE_METHODS = ['FIXED_PER_FLAT', 'PER_SQFT', 'PER_UNIT'] as const;
export const APPLIES_TO = ['ALL_FLATS', 'RENTED_FLATS', 'SELECTED_FLATS'] as const;
export const RATE_MAX = { FIXED_PER_FLAT: 1_000_000, PER_SQFT: 1_000, PER_UNIT: 100_000 } as const;
export type ChargeMethodName = (typeof CHARGE_METHODS)[number];
export const MAX_ACTIVE_HEADS = 30;

const MONEY = /^\d{1,7}(\.\d{1,2})?$/;

/** A rate as typed: empty text means "none". */
export function parseRate(value: string | undefined | null): string | null {
  const v = (value ?? '').trim();
  return v === '' ? null : v;
}

function rateOk(value: string, method: ChargeMethodName): boolean {
  if (!MONEY.test(value)) return false;
  const n = Number(value);
  return n >= 0.01 && n <= RATE_MAX[method];
}

export interface RateFields {
  residentialRate?: string | null;
  commercialRate?: string | null;
  unitRate?: string | null;
}

/** Field errors of a rate for a method (AC-5.2, AC-6.1); the keys are the field names, the values are message keys. */
export function checkRate(method: ChargeMethodName, rate: RateFields, prefix = ''): Record<string, string> {
  const errors: Record<string, string> = {};
  const res = parseRate(rate.residentialRate);
  const com = parseRate(rate.commercialRate);
  const unit = parseRate(rate.unitRate);
  if (method === 'PER_UNIT') {
    if (unit === null) errors[`${prefix}unitRate`] = 'validation.rateRequired';
    else if (!rateOk(unit, method)) errors[`${prefix}unitRate`] = 'validation.rateRange';
    if (res !== null) errors[`${prefix}residentialRate`] = 'validation.rateNotForMethod';
    if (com !== null) errors[`${prefix}commercialRate`] = 'validation.rateNotForMethod';
    return errors;
  }
  if (unit !== null) errors[`${prefix}unitRate`] = 'validation.rateNotForMethod';
  if (res === null && com === null) errors[`${prefix}residentialRate`] = 'validation.rateRequired';
  if (res !== null && !rateOk(res, method)) errors[`${prefix}residentialRate`] = 'validation.rateRange';
  if (com !== null && !rateOk(com, method)) errors[`${prefix}commercialRate`] = 'validation.rateRange';
  return errors;
}

const text = (max: number, min = 0) =>
  z
    .string()
    .trim()
    .min(min, { error: min > 0 ? 'validation.required' : undefined })
    .max(max, { error: 'validation.size' })
    .refine(isSafeText, { error: 'validation.text' })
    .refine((v) => v === '' || startsWithLetterOrDigit(v), { error: 'validation.text' });

/** The charge head form (S-F004-2). The rate is checked together with the method by {@link checkRate}. */
export const chargeHeadSchema = z
  .object({
    name: text(60, 2),
    description: text(200),
    method: z.enum(CHARGE_METHODS, { error: 'validation.required' }),
    appliesTo: z.enum(APPLIES_TO, { error: 'validation.required' }),
    displayOrder: z
      .string()
      .trim()
      .regex(/^\d{1,3}$/, { error: 'validation.size' }),
    residentialRate: z.string().optional(),
    commercialRate: z.string().optional(),
    unitRate: z.string().optional(),
  })
  .superRefine((v, ctx) => {
    if (v.method === 'PER_UNIT' && v.appliesTo !== 'SELECTED_FLATS') {
      ctx.addIssue({ code: 'custom', path: ['appliesTo'], message: 'validation.perUnitNeedsSelected' });
    }
    for (const [path, message] of Object.entries(checkRate(v.method, v))) {
      ctx.addIssue({ code: 'custom', path: [path], message });
    }
  });
export type ChargeHeadFormInput = z.input<typeof chargeHeadSchema>;

/** A new rate from a month on (S-F004-3). */
export const newRateSchema = z
  .object({
    method: z.enum(CHARGE_METHODS),
    effectiveFrom: z.string().regex(/^\d{4}-(0[1-9]|1[0-2])$/, { error: 'validation.required' }),
    residentialRate: z.string().optional(),
    commercialRate: z.string().optional(),
    unitRate: z.string().optional(),
  })
  .superRefine((v, ctx) => {
    for (const [path, message] of Object.entries(checkRate(v.method, v))) {
      ctx.addIssue({ code: 'custom', path: [path], message });
    }
  });

/** Late-fee method names, as the API sends them (F-005 AC-10.x). */
export const LATE_FEE_METHODS = ['OFF', 'SIMPLE_INTEREST', 'FIXED_AMOUNT'] as const;
export type LateFeeMethodName = (typeof LATE_FEE_METHODS)[number];
/** The limits of the backend `LateFeeRules`: interest 0.01 to 21.00 % a year, fixed 1.00 to 5,000.00, grace 0 to 30 days. */
export const LATE_FEE_LIMITS = { rateMax: 21, amountMax: 5000, graceMax: 30 } as const;

const TWO_DECIMALS = /^\d{1,7}(\.\d{1,2})?$/;

/** The messages (translation keys) of the late-fee fields as typed; an empty object means all is well. */
export function checkLateFee(v: {
  lateMethod?: string;
  lateRate?: string;
  lateAmount?: string;
  lateGrace?: string;
}): Partial<Record<'lateRate' | 'lateAmount' | 'lateGrace', string>> {
  const out: Partial<Record<'lateRate' | 'lateAmount' | 'lateGrace', string>> = {};
  const method = v.lateMethod ?? 'OFF';
  if (method === 'OFF') return out;
  if (method === 'SIMPLE_INTEREST') {
    const r = (v.lateRate ?? '').trim();
    if (!TWO_DECIMALS.test(r) || Number(r) < 0.01 || Number(r) > LATE_FEE_LIMITS.rateMax)
      out.lateRate = 'validation.lateFeeRate';
  } else {
    const a = (v.lateAmount ?? '').trim();
    if (!TWO_DECIMALS.test(a) || Number(a) < 1 || Number(a) > LATE_FEE_LIMITS.amountMax)
      out.lateAmount = 'validation.lateFeeAmount';
  }
  const g = (v.lateGrace ?? '').trim();
  if (!/^\d{1,2}$/.test(g) || Number(g) > LATE_FEE_LIMITS.graceMax) out.lateGrace = 'validation.lateFeeGrace';
  return out;
}

/** The billing settings form (S-F004-1). Bill day 1..28, due days 0..60, note up to 500 characters with line breaks. */
export const billingSettingsSchema = z
  .object({
    autoBilling: z.boolean(),
    firstBillingMonth: z
      .string()
      .regex(/^\d{4}-(0[1-9]|1[0-2])$/, { error: 'validation.required' })
      .or(z.literal('')),
    billDay: z
      .string()
      .trim()
      .regex(/^\d{1,2}$/, { error: 'validation.max' })
      .refine((v) => Number(v) >= 1 && Number(v) <= 28, { error: 'validation.max' }),
    dueDays: z
      .string()
      .trim()
      .regex(/^\d{1,2}$/, { error: 'validation.max' })
      .refine((v) => Number(v) >= 0 && Number(v) <= 60, { error: 'validation.max' }),
    billNote: z
      .string()
      .max(500, { error: 'validation.size' })
      .refine((v) => isSafeText(v, { allowLineBreaks: true }), { error: 'validation.text' }),
    lateMethod: z.enum(LATE_FEE_METHODS).optional(),
    lateRate: z.string().optional(),
    lateAmount: z.string().optional(),
    lateGrace: z.string().optional(),
  })
  .superRefine((v, ctx) => {
    for (const [field, message] of Object.entries(checkLateFee(v)))
      ctx.addIssue({ code: 'custom', path: [field], message });
  });
export type BillingSettingsFormInput = z.input<typeof billingSettingsSchema>;

/** A reason to cancel bills: 5 to 200 characters (AC-11.1). */
export const cancelReasonSchema = z.object({
  reason: z
    .string()
    .trim()
    .min(5, { error: 'validation.size' })
    .max(200, { error: 'validation.size' })
    .refine(isSafeText, { error: 'validation.text' }),
});

/** Cancel several bills at once: the reason, and `label` typed as shown, ignoring case and spaces at the ends. `message` is the key for a wrong text. */
export const cancelTypedSchema = (label: string, message: string) =>
  cancelReasonSchema.extend({
    typed: z.string().refine((v) => v.trim().toLowerCase() === label.trim().toLowerCase(), { error: message }),
  });

/** Cancel all bills of a month: the month is typed as shown, e.g. "December 2026" (AC-11.3). */
export const cancelMonthSchema = (label: string) => cancelTypedSchema(label, 'validation.confirmMonth');

/** The messages (translation keys) of one opening-balance row as typed: dues or advance, never both; at most 9,999,999.99 with two decimals (AC-8.x). */
export function checkOpeningRow(v: { owes?: string; advance?: string }): {
  owes?: string;
  advance?: string;
  both?: string;
} {
  const out: { owes?: string; advance?: string; both?: string } = {};
  const owes = (v.owes ?? '').trim();
  const advance = (v.advance ?? '').trim();
  const bad = (x: string) => x !== '' && !/^\d{1,7}(\.\d{1,2})?$/.test(x);
  if (bad(owes)) out.owes = 'validation.money';
  if (bad(advance)) out.advance = 'validation.money';
  if (owes !== '' && advance !== '') out.both = 'opening.both';
  return out;
}
