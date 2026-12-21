import { formatDateOnly } from './date';
import { formatMonth } from './month';

export interface DueLabelInput {
  kind?: 'OPENING' | 'BILL' | 'ADVANCE' | 'OTHER';
  billNumber?: string;
  billingMonth?: string;
  duesBefore?: string;
}

/** "Dues before 01-Dec-2026" for opening dues, `other` ("Other dues of the flat", only in the resident view of a payment, ruling 2) for the folded row, "2026-27/000123 · Dec 2026" for a bill (design 6.1). `before` is the translated "Dues before {{date}}". */
export function dueLabel(
  due: DueLabelInput,
  before: (date: string) => string,
  advance: string,
  other = '',
): string {
  if (due.kind === 'OPENING') return before(due.duesBefore ? formatDateOnly(due.duesBefore) : '');
  if (due.kind === 'ADVANCE') return advance;
  if (due.kind === 'OTHER') return other;
  const month = due.billingMonth ? ` · ${formatMonth(due.billingMonth)}` : '';
  return `${due.billNumber ?? ''}${month}`;
}

/** The translation key of a payment status of a bill. */
export const billPaymentStatusKey = (status: string | undefined): string =>
  status ? `payments.billStatus.${status}` : 'payments.billStatus.NONE';

/** True when what is still to pay on a due, a decimal string, is nothing: the payment settles it in full (F-005 AC-3.2). */
export function isSettledInFull(outstandingAfter: string | undefined): boolean {
  return /^0+(\.0+)?$/.test(outstandingAfter ?? '0');
}
