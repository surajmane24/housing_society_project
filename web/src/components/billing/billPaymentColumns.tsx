import { billPaymentLabel, formatInr } from '@hsp/shared/format';
import type { TFunction } from 'i18next';
import type { Column } from '@/components/list/DataTable';

interface PaymentFields {
  billNumber?: string;
  status?: string;
  paymentStatus?: string;
  overdue?: boolean;
  outstanding?: string;
}

/**
 * The two columns "Payment" (Unpaid, Partly paid or Paid, plus Overdue) and "Outstanding" of a bill list: the committee list and My bills show the
 * same words (AC-7.1). A cancelled bill has no payment status: only its status column says "Cancelled".
 */
export function billPaymentColumns<T extends PaymentFields>(t: TFunction): Column<T>[] {
  return [
    {
      key: 'payment',
      header: t('billing.bills.columns.payment'),
      wrap: 'words',
      cell: (b) =>
        b.paymentStatus ? (
          <span data-testid={`payment-status-${b.billNumber}`}>{billPaymentLabel(t, b.paymentStatus, b.overdue)}</span>
        ) : (
          t('payments.billStatus.NONE')
        ),
    },
    {
      key: 'outstanding',
      header: t('billing.bills.columns.outstanding'),
      cell: (b) => (
        <span className="block text-right whitespace-nowrap">{b.outstanding ? formatInr(b.outstanding) : ''}</span>
      ),
    },
  ];
}
