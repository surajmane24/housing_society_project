import type { StatementColumns, StatementFlatShare, StatementLayout } from '../api/statements';
import { textProblem } from './cleanText';
import { paise, PAYMENT_REFERENCE } from './payments';
import { isSafeText, startsWithLetterOrDigit, stripSpaces } from './text';
import { z } from './zod';

/** A bank account (S-66, AC-1.1): a short name and the last 4 digits. The same rules as `BankAccountCreate` of the backend. */
export const bankAccountSchema = z.object({
  name: z
    .string()
    .transform(stripSpaces)
    .superRefine((name, ctx) => {
      const message =
        textProblem(name, { min: 2, max: 40, lineBreaks: false }) ??
        (startsWithLetterOrDigit(name) ? null : 'validation.text');
      if (message) ctx.addIssue({ code: 'custom', message });
    }),
  last4: z
    .string()
    .trim()
    .min(1, { error: 'validation.required' })
    .regex(/^[0-9]{4}$/, { error: 'validation.last4' }),
});
export type BankAccountFormInput = z.input<typeof bankAccountSchema>;

export type StatementField = keyof StatementColumns;
export type AmountForm = StatementLayout['amountForm'];
export const AMOUNT_FORMS: readonly AmountForm[] = ['TWO_COLUMNS', 'ONE_COLUMN_DRCR_COLUMN', 'ONE_COLUMN_CR_SUFFIX'];
/** HSP looks for the headings in the first rows only; a person may choose one of them. */
export const HEADING_ROW_MAX = 40;

/** The columns to choose for a form of the amounts, in the order of the screen, and whether the statement must have them (AC-2.3, AC-2.4). */
export function statementFields(form: AmountForm): { field: StatementField; required: boolean }[] {
  const money: { field: StatementField; required: boolean }[] =
    form === 'TWO_COLUMNS'
      ? [
          { field: 'moneyIn', required: true },
          { field: 'moneyOut', required: false },
        ]
      : [
          { field: 'amount', required: true },
          ...(form === 'ONE_COLUMN_DRCR_COLUMN' ? [{ field: 'drCr' as const, required: true }] : []),
        ];
  return [
    { field: 'date', required: true },
    { field: 'text', required: true },
    ...money,
    { field: 'reference', required: false },
    { field: 'balance', required: false },
  ];
}

const isSet = (column: number | null | undefined): column is number => column !== undefined && column !== null;

/** The layout with only the columns that belong to its form: another form leaves no column behind that the person no longer sees. */
export function withAmountForm(layout: StatementLayout, form: AmountForm): StatementLayout {
  const columns: StatementColumns = {};
  for (const { field } of statementFields(form)) {
    const column = layout.columns[field];
    if (isSet(column)) columns[field] = column;
  }
  return { ...layout, amountForm: form, columns };
}

/** What is wrong with the chosen columns, field by field; the same rules as `StatementLayout.problems` of the backend. Empty: it may be sent. */
export function layoutProblems(layout: StatementLayout): Partial<Record<StatementField, string>> {
  const problems: Partial<Record<StatementField, string>> = {};
  const used = new Set<number>();
  for (const { field, required } of statementFields(layout.amountForm)) {
    const column = layout.columns[field];
    if (!isSet(column)) {
      if (required) problems[field] = 'validation.required';
    } else if (used.has(column)) problems[field] = 'validation.columnTwice';
    else used.add(column);
  }
  return problems;
}

/** The reference a person types for a line, as the server stores it; an empty text takes back what was typed (AC-6.4). */
export const lineReferenceSchema = z
  .string()
  .transform((typed) => stripSpaces(typed).toUpperCase())
  .refine((v) => v === '' || PAYMENT_REFERENCE.test(v), { error: 'validation.reference' });

/** "Received from" of a line: at most 100 characters; an empty text takes back what was typed. */
export const lineReceivedFromSchema = z
  .string()
  .transform(stripSpaces)
  .refine((v) => Array.from(v).length <= 100, { error: 'validation.size' })
  .refine((v) => isSafeText(v), { error: 'validation.text' });

/** The most flats one line is split to. */
export const SPLIT_MAX = 10;
/** What is not placed yet of `open`, as a decimal string (negative: too much); null while an amount is not readable. */
export function restToPlace(open: string, amounts: readonly string[]): string | null {
  const whole = paise(open);
  if (whole === null) return null;
  let rest = whole;
  for (const amount of amounts) {
    const part = amount.trim() === '' ? 0n : paise(amount);
    if (part === null) return null;
    rest -= part;
  }
  const size = rest < 0n ? -rest : rest;
  return `${rest < 0n ? '-' : ''}${size / 100n}.${String(size % 100n).padStart(2, '0')}`;
}

/**
 * What is wrong with the flats of a line (AC-6.2, AC-6.3): one problem for each row, null where it is fine, and `sum` when the amounts together are not
 * exactly what is open. `parts` is what may be sent, only when nothing is wrong.
 */
export function checkParts(
  open: string,
  rows: readonly { flatId: string; amount: string }[],
): {
  rows: { flatId?: string; amount?: string }[];
  sum: string | null;
  parts: StatementFlatShare[] | null;
} {
  const seen = new Set<string>();
  const problems = rows.map(({ flatId, amount }) => {
    const problem: { flatId?: string; amount?: string } = {};
    if (flatId === '') problem.flatId = 'validation.required';
    else if (seen.has(flatId)) problem.flatId = 'validation.flatTwice';
    seen.add(flatId);
    const value = paise(amount);
    if (amount.trim() === '') problem.amount = 'validation.required';
    else if (value === null || value < 1n || value > 999_999_999n) problem.amount = 'validation.money';
    return problem;
  });
  const fine = problems.every((p) => !p.flatId && !p.amount) && rows.length >= 1 && rows.length <= SPLIT_MAX;
  const sum =
    fine &&
    restToPlace(
      open,
      rows.map((r) => r.amount),
    ) !== '0.00'
      ? 'validation.partsSum'
      : null;
  return {
    rows: problems,
    sum,
    parts: fine && sum === null ? rows.map((r) => ({ flatId: r.flatId, amount: r.amount.trim() })) : null,
  };
}
