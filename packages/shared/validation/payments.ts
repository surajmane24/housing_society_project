import { z } from './zod';
import { isSafeText } from './text';

export const PAYMENT_MODES = ['CASH', 'UPI', 'BANK_TRANSFER', 'CHEQUE'] as const;
export type PaymentModeName = (typeof PAYMENT_MODES)[number];
export const REVERSAL_KINDS = ['PAYMENT_FAILED', 'ENTERED_BY_MISTAKE'] as const;
/** Cash of this much or more is refused (AC-3.5, Income Tax Act section 269ST). */
export const CASH_LIMIT = '200000.00';
export const AMOUNT_MAX = '9999999.99';

/** The payment form as typed. Texts are trimmed by `checkPayment`. */
export interface PaymentFormValues {
  amount: string;
  mode: PaymentModeName;
  receivedOn: string;
  reference: string;
  chequeNumber: string;
  chequeDate: string;
  bankName: string;
  receivedFrom: string;
  remark: string;
}

/** Paise from a decimal string with at most two decimals; null when it is not one. */
function paise(value: string): bigint | null {
  const m = /^(\d{1,8})(?:\.(\d{1,2}))?$/.exec(value.trim());
  if (!m) return null;
  return BigInt(m[1]!) * 100n + BigInt((m[2] ?? '').padEnd(2, '0') || '0');
}

const asDate = (iso: string): Date | null => (/^\d{4}-\d{2}-\d{2}$/.test(iso) ? new Date(`${iso}T00:00:00Z`) : null);

function addDays(iso: string, days: number): string {
  const d = new Date(`${iso}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
}

/** The same date minus whole months; a day that does not exist moves to the last day (31 May minus 3 months is 29 Feb). */
function minusMonths(iso: string, months: number): string {
  const d = new Date(`${iso}T00:00:00Z`);
  const day = d.getUTCDate();
  d.setUTCDate(1);
  d.setUTCMonth(d.getUTCMonth() - months);
  const last = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + 1, 0)).getUTCDate();
  d.setUTCDate(Math.min(day, last));
  return d.toISOString().slice(0, 10);
}

/** The text-field rule of the server: 2 to `max` characters, no control, format or line-break characters. */
function textProblem(value: string, min: number, max: number): string | null {
  const v = value.trim();
  if (v.length === 0) return 'validation.required';
  if (Array.from(v).length < min || Array.from(v).length > max) return 'validation.size';
  return isSafeText(v) ? null : 'validation.text';
}

/**
 * The same rules as `PaymentRules` of the backend (design 3.2), field by field. Returns `{ field: messageKey }`; an empty object
 * means the form may be sent. `today` is the business date in India (`todayIst()`).
 */
export function checkPayment(v: PaymentFormValues, today: string): Record<string, string> {
  const e: Record<string, string> = {};
  const amount = paise(v.amount);
  if (v.amount.trim() === '') e.amount = 'validation.required';
  else if (amount === null || amount < 1n || amount > 999_999_999n) e.amount = 'validation.money';
  else if (v.mode === 'CASH' && amount >= 20_000_000n) e.amount = 'validation.cashLimit';

  if (v.receivedOn === '' || !asDate(v.receivedOn)) e.receivedOn = 'validation.required';
  else if (v.receivedOn > today) e.receivedOn = 'validation.dateFuture';
  else if (v.receivedOn < addDays(today, -365)) e.receivedOn = 'validation.receivedTooOld';

  const reference = v.reference.trim().toUpperCase();
  if (v.mode === 'UPI' || v.mode === 'BANK_TRANSFER') {
    if (reference === '') e.reference = 'validation.required';
    else if (!/^[0-9A-Z]{6,35}$/.test(reference)) e.reference = 'validation.reference';
  } else if (reference !== '') e.reference = 'validation.fieldNotForMode';

  if (v.mode === 'CHEQUE') {
    const number = v.chequeNumber.trim();
    if (number === '') e.chequeNumber = 'validation.required';
    else if (!/^[0-9]{6}$/.test(number)) e.chequeNumber = 'validation.chequeNumber';
    if (v.chequeDate === '') e.chequeDate = 'validation.required';
    else if (!asDate(v.chequeDate)) e.chequeDate = 'validation.chequeDate';
    else if (asDate(v.receivedOn) && (v.chequeDate > v.receivedOn || v.chequeDate < minusMonths(v.receivedOn, 3)))
      e.chequeDate = 'validation.chequeDate';
    const bank = textProblem(v.bankName, 2, 60);
    if (bank) e.bankName = bank;
  } else {
    if (v.chequeNumber.trim() !== '') e.chequeNumber = 'validation.fieldNotForMode';
    if (v.chequeDate !== '') e.chequeDate = 'validation.fieldNotForMode';
    if (v.bankName.trim() !== '') e.bankName = 'validation.fieldNotForMode';
  }
  const from = textProblem(v.receivedFrom, 2, 100);
  if (from) e.receivedFrom = from;
  if (v.remark.trim() !== '') {
    if (Array.from(v.remark.trim()).length > 200) e.remark = 'validation.size';
    else if (!isSafeText(v.remark.trim())) e.remark = 'validation.text';
  }
  return e;
}

/** What goes to the server: trimmed, the reference in upper case, empty fields left out. */
export function paymentBody(flatId: string, v: PaymentFormValues, confirmDuplicateReference = false) {
  const t = (s: string) => (s.trim() === '' ? undefined : s.trim());
  return {
    flatId,
    amount: v.amount.trim(),
    mode: v.mode,
    receivedOn: v.receivedOn,
    reference: v.mode === 'UPI' || v.mode === 'BANK_TRANSFER' ? t(v.reference)?.toUpperCase() : undefined,
    chequeNumber: v.mode === 'CHEQUE' ? t(v.chequeNumber) : undefined,
    chequeDate: v.mode === 'CHEQUE' ? t(v.chequeDate) : undefined,
    bankName: v.mode === 'CHEQUE' ? t(v.bankName) : undefined,
    receivedFrom: v.receivedFrom.trim(),
    remark: t(v.remark),
    confirmDuplicateReference,
  };
}

/** A reason to reverse a payment: 5 to 200 characters, the same rule as for cancelling bills (AC-5.1). */
export const reverseReasonSchema = z.object({
  kind: z.enum(REVERSAL_KINDS),
  reason: z
    .string()
    .trim()
    .min(5, { error: 'validation.size' })
    .max(200, { error: 'validation.size' })
    .refine(isSafeText, { error: 'validation.text' }),
});
