import { cancelTypedSchema } from './billing';
import { isSafeText } from './text';
import { z } from './zod';

/** The same limits as the backend `OneTimeChargeRules` (F-006 design 3.3). */
export const CHARGE_CATEGORIES = ['REPAIRS', 'EVENT', 'FINE', 'OTHER'] as const;
export const ONE_TIME_METHODS = ['FIXED_PER_FLAT', 'PER_SQFT'] as const;
export const ONE_TIME_APPLIES_TO = ['ALL_FLATS', 'SELECTED_FLATS'] as const;
export type OneTimeMethod = (typeof ONE_TIME_METHODS)[number];
/** The limits of the amount per flat and of the rate per sq.ft, as decimal strings (BR-5). */
export const ONE_TIME_RATE_MIN = '0.01';
export const ONE_TIME_RATE_MAX = { FIXED_PER_FLAT: '9999999.99', PER_SQFT: '1000.00' } as const;
export const CHARGE_LIMITS = { titleMin: 3, titleMax: 60, descriptionMax: 200, flatsMax: 5000 } as const;

/** Paise of a decimal string that has at most two decimals (zeros after them do not count); null when it is not one. */
function paise(value: string): bigint | null {
  const m = /^(-?)(\d{1,12})(?:\.(\d{1,2})0*)?$/.exec(value);
  if (!m) return null;
  const amount = BigInt(m[2]!) * 100n + BigInt((m[3] ?? '').padEnd(2, '0'));
  return m[1] ? -amount : amount;
}

/**
 * The form of a one-time charge as typed (S-43). `dates` is the first and the last due date the server allows (`ChargeDefaults`), never
 * worked out from the clock of the browser. The messages are translation keys; `chargeFieldText` gives them their limits.
 */
export const chargeFormSchema = (dates: { min: string; max: string }) =>
  z
    .object({
      title: z
        .string()
        .trim()
        .min(1, { error: 'validation.required', abort: true })
        .min(CHARGE_LIMITS.titleMin, { error: 'validation.size' })
        .max(CHARGE_LIMITS.titleMax, { error: 'validation.size' })
        .refine(isSafeText, { error: 'validation.text' }),
      category: z.enum(CHARGE_CATEGORIES, { error: 'validation.required' }),
      description: z
        .string()
        .trim()
        .max(CHARGE_LIMITS.descriptionMax, { error: 'validation.size' })
        .refine(isSafeText, { error: 'validation.text' }),
      method: z.enum(ONE_TIME_METHODS, { error: 'validation.methodNotAllowed' }),
      rate: z.string().trim(),
      appliesTo: z.enum(ONE_TIME_APPLIES_TO, { error: 'validation.appliesToNotAllowed' }),
      flatIds: z.array(z.string()),
      dueDate: z.string(),
    })
    .superRefine((v, ctx) => {
      const problem = (path: string, message: string) => ctx.addIssue({ code: 'custom', path: [path], message });
      if (v.rate === '') problem('rate', 'validation.required');
      else {
        const amount = paise(v.rate);
        const max = paise(ONE_TIME_RATE_MAX[v.method])!;
        if (amount === null) problem('rate', 'validation.money');
        else if (amount < 1n || amount > max) problem('rate', 'validation.rateRange');
      }
      if (v.dueDate === '') problem('dueDate', 'validation.required');
      else if (v.dueDate < dates.min || v.dueDate > dates.max) problem('dueDate', 'validation.dateRange');
      if (v.appliesTo === 'ALL_FLATS') {
        if (v.flatIds.length > 0) problem('flatIds', 'validation.flatsNotForAll');
      } else if (v.flatIds.length === 0) problem('flatIds', 'validation.flatsRequired');
      else if (v.flatIds.length > CHARGE_LIMITS.flatsMax) problem('flatIds', 'validation.size');
      else if (new Set(v.flatIds).size !== v.flatIds.length) problem('flatIds', 'validation.duplicate');
    });

export interface ChargeFormValues {
  title: string;
  category: string;
  description: string;
  method: OneTimeMethod;
  rate: string;
  appliesTo: (typeof ONE_TIME_APPLIES_TO)[number];
  flatIds: string[];
  dueDate: string;
}

/** The field errors of the form as `{ field: messageKey }`, the first one of each field; an empty object means it may be sent. */
export function checkCharge(v: ChargeFormValues, dates: { min: string; max: string }): Record<string, string> {
  const out: Record<string, string> = {};
  // zod skips the rules over the whole object while a field is wrong; the second run has good texts, so every error shows at once, as on the server
  const parsed = chargeFormSchema(dates).safeParse(v);
  const rest = chargeFormSchema(dates).safeParse({ ...v, title: 'xxx', description: '', category: 'OTHER' });
  for (const r of [parsed, rest])
    for (const issue of r.success ? [] : r.error.issues) out[String(issue.path[0])] ??= issue.message;
  return out;
}

/** What goes to the server: trimmed, an empty description left out, flats only for "Selected flats". */
export function chargeBody(v: ChargeFormValues) {
  const description = v.description.trim();
  return {
    title: v.title.trim(),
    category: v.category as (typeof CHARGE_CATEGORIES)[number],
    ...(description === '' ? {} : { description }),
    method: v.method,
    rate: v.rate.trim(),
    appliesTo: v.appliesTo,
    ...(v.appliesTo === 'SELECTED_FLATS' ? { flatIds: v.flatIds } : {}),
    dueDate: v.dueDate,
  };
}

/** Cancel a whole charge: the reason, and the number of live bills typed as shown (AC-5.3). */
export const cancelChargeSchema = (liveBills: number) =>
  cancelTypedSchema(String(liveBills), 'validation.confirmBills');
