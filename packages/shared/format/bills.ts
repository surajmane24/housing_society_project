import type { Translate } from '../api/errors';
import { formatMonth } from './month';

export interface BillLabelInput {
  kind?: 'MONTHLY' | 'ONE_TIME' | undefined;
  billingMonth?: string | undefined;
  /** The title of the charge; only a one-time bill has one. */
  title?: string | undefined;
}

/**
 * What a bill is for, in every list, row and heading of web and phone: "December 2026" for a monthly bill, the title of the charge for a
 * one-time bill, which has no month (F-006 AC-4.3, 4.4). The one place that decides between the two.
 */
export function billLabel(bill: BillLabelInput): string {
  if (bill.kind === 'ONE_TIME') return bill.title ?? '';
  return bill.billingMonth ? formatMonth(bill.billingMonth) : '';
}

/** The heading of a bill: "Maintenance bill for December 2026", or "One-time charge · Repairs and works" (AC-4.4). */
export function billHeading(t: Translate, bill: BillLabelInput & { category?: string | undefined }): string {
  if (bill.kind === 'ONE_TIME')
    return t('billing.bill.oneTime', { category: t(`billing.chargeCategory.${bill.category ?? 'OTHER'}`) });
  return t('billing.bill.maintenanceBill', { month: billLabel(bill) });
}
