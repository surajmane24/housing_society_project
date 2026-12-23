import type { FileLimits } from './files';
import { isSafeText, startsWithLetterOrDigit } from './text';
import { z } from './zod';

/** BR-6, in the order of the requirements. */
export const EXPENSE_CATEGORIES = [
  'ELECTRICITY',
  'WATER',
  'SECURITY',
  'HOUSEKEEPING',
  'REPAIRS_MAINTENANCE',
  'LIFT',
  'STAFF_SALARIES',
  'GARDEN_PEST_CONTROL',
  'INSURANCE',
  'TAXES_STATUTORY',
  'AUDIT_LEGAL_PROFESSIONAL',
  'EVENTS_FESTIVALS',
  'OFFICE_BANK_CHARGES',
  'OTHER',
] as const;
export type ExpenseCategoryName = (typeof EXPENSE_CATEGORIES)[number];
export const EXPENSE_STATUSES = ['RECORDED', 'WAITING_APPROVAL', 'APPROVED', 'REJECTED', 'CANCELLED'] as const;
export type ExpenseStatusName = (typeof EXPENSE_STATUSES)[number];
/** BR-11: only these are in a total (backend `ExpenseStatus.COUNTED`). */
export const COUNTED_STATUSES = ['RECORDED', 'APPROVED'] as const satisfies readonly ExpenseStatusName[];
export const EXPENSE_PAYMENT_MODES = ['CASH', 'CHEQUE', 'UPI', 'BANK_TRANSFER'] as const;

/** The limits of the backend `ExpenseRules`; lengths in characters (code points), so an emoji is one. */
export const EXPENSE_LIMITS = {
  amountMin: '0.01',
  amountMax: '99999999.99',
  maxAgeDays: 365,
  vendorMin: 2,
  vendorMax: 100,
  descriptionMax: 200,
  billNumberMax: 30,
  paymentReferenceMax: 35,
  reasonMin: 5,
  reasonMax: 200,
  searchMin: 2,
  searchMax: 100,
} as const;

/** BR-12, the backend `ExpenseFiles.BILLS`. */
export const EXPENSE_FILE_LIMITS: FileLimits = {
  kinds: ['JPEG', 'PNG', 'PDF'],
  maxBytes: 5 * 1024 * 1024,
  maxFiles: 5,
  maxPixels: 50_000_000,
  maxSide: 2000,
};

/** The form of an expense as typed (S-46). */
export interface ExpenseFormValues {
  expenseDate: string;
  category: string;
  vendor: string;
  amount: string;
  description: string;
  billNumber: string;
  paymentMode: string;
  paymentReference: string;
}

/** The spaces `String.strip` of the server removes; a no-break space stays there and so it stays here (`trim` would remove it). */
const EDGE_SPACES =
  /^[ \u1680\u2000-\u2006\u2008-\u200a\u205f\u3000]+|[ \u1680\u2000-\u2006\u2008-\u200a\u205f\u3000]+$/g;

/** The text as the server reads it. One with a refused character stays as typed: a tab at its end is an error, not a space. */
function clean(text: string): string {
  return isSafeText(text) ? text.replace(EDGE_SPACES, '') : text;
}

const characters = (text: string) => Array.from(text).length;

function textProblem(value: string, min: number, max: number): string | null {
  const text = clean(value);
  if (text === '') return min > 0 ? 'validation.required' : null;
  if (!isSafeText(text)) return 'validation.text';
  return characters(text) < min || characters(text) > max ? 'validation.size' : null;
}

/** Paise of a plain decimal with at most two decimals; null for anything else (`1e3`, `-1`, `1.234`, `12,500`). */
function paise(value: string): bigint | null {
  const m = /^(\d{1,12})(?:\.(\d{1,2}))?$/.exec(value);
  return m ? BigInt(m[1]!) * 100n + BigInt((m[2] ?? '').padEnd(2, '0')) : null;
}

/** The first and the last expense date that may be saved on `today` (AC-1.6). */
export function expenseDateLimits(today: string): { min: string; max: string } {
  const first = new Date(`${today}T00:00:00Z`);
  first.setUTCDate(first.getUTCDate() - EXPENSE_LIMITS.maxAgeDays);
  return { min: first.toISOString().slice(0, 10), max: today };
}

/**
 * The same rules as the backend `ExpenseRules` (proved by `test-fixtures/expense-rules.json`, which both tests read): every wrong field with its
 * message key, all at once (AC-1.4 to 1.6). `today` is the day in India (`todayIst()`). An empty object means the form may be sent.
 */
export function checkExpense(v: ExpenseFormValues, today: string): Record<string, string> {
  const e: Record<string, string> = {};
  const put = (field: string, problem: string | null) => {
    if (problem) e[field] = problem;
  };
  const dates = expenseDateLimits(today);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(v.expenseDate)) e.expenseDate = 'validation.required';
  else if (v.expenseDate < dates.min || v.expenseDate > dates.max) e.expenseDate = 'validation.dateRange';

  if (v.category === '') e.category = 'validation.required';
  else if (!(EXPENSE_CATEGORIES as readonly string[]).includes(v.category)) e.category = 'validation.invalid';

  const vendor = clean(v.vendor);
  if (vendor !== '' && isSafeText(vendor) && !startsWithLetterOrDigit(vendor)) e.vendor = 'validation.text';
  else put('vendor', textProblem(v.vendor, EXPENSE_LIMITS.vendorMin, EXPENSE_LIMITS.vendorMax));

  const amount = paise(v.amount.trim());
  if (v.amount.trim() === '') e.amount = 'validation.required';
  else if (amount === null || amount < 1n || amount > paise(EXPENSE_LIMITS.amountMax)!)
    e.amount = 'validation.amountRange';

  put('description', textProblem(v.description, 0, EXPENSE_LIMITS.descriptionMax));
  put('billNumber', textProblem(v.billNumber, 0, EXPENSE_LIMITS.billNumberMax));
  if (v.paymentMode !== '' && !(EXPENSE_PAYMENT_MODES as readonly string[]).includes(v.paymentMode))
    e.paymentMode = 'validation.invalid';
  put('paymentReference', textProblem(v.paymentReference, 0, EXPENSE_LIMITS.paymentReferenceMax));
  return e;
}

/** What goes to the server: trimmed, empty optional fields left out, and exactly the files the expense shall have. Only for a checked form. */
export function expenseBody(v: ExpenseFormValues, fileIds: string[]) {
  const optional = <K extends string>(name: K, value: string) =>
    (clean(value) === '' ? {} : { [name]: clean(value) }) as { [P in K]?: string };
  return {
    expenseDate: v.expenseDate,
    category: v.category as ExpenseCategoryName,
    vendor: clean(v.vendor),
    amount: v.amount.trim(),
    ...optional('description', v.description),
    ...optional('billNumber', v.billNumber),
    ...(v.paymentMode === '' ? {} : { paymentMode: v.paymentMode as (typeof EXPENSE_PAYMENT_MODES)[number] }),
    ...optional('paymentReference', v.paymentReference),
    fileIds,
  };
}

/** The reason of a cancel or a rejection: 5 to 200 characters after trimming (AC-4.5, 6.3), as `ExpenseRules.requireReason`. */
export const expenseReasonSchema = z.object({
  reason: z
    .string()
    .transform(clean)
    .superRefine((reason, ctx) => {
      const message = textProblem(reason, EXPENSE_LIMITS.reasonMin, EXPENSE_LIMITS.reasonMax);
      if (message) ctx.addIssue({ code: 'custom', message });
    }),
});

/** The search text to send: the text when it can be searched for, `''` for an empty box, null while it is too short or cannot be used (AC-3.3). */
export function expenseSearch(text: string): string | null {
  if (text.trim() === '') return '';
  return textProblem(text, EXPENSE_LIMITS.searchMin, EXPENSE_LIMITS.searchMax) ? null : clean(text);
}
