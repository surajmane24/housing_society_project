'use client';

import type { OpenDue } from '@hsp/shared/api';
import { billPaymentStatusKey, dueLabel, formatDateOnly, formatInr } from '@hsp/shared/format';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { type Column, DataTable } from '@/components/list/DataTable';

/**
 * The open dues of a flat, oldest first, with the overdue ones marked; the others say "Unpaid" or "Partly paid" (B-043). Used by the flat account and by My dues (`linkBills="mine"` links to My bills).
 * `stackOnSmall` (the dues card of the Record payment form, BUG-8): below 640 px the due date, "Still to pay" and the status move under the due, so the
 * card never scrolls sideways at 390 px. Off by default: the account page keeps its table.
 */
export function OpenDuesList({
  dues,
  linkBills = false,
  stackOnSmall = false,
}: {
  dues: OpenDue[];
  linkBills?: boolean | 'mine';
  stackOnSmall?: boolean;
}) {
  const { t } = useTranslation();
  const columns: Column<OpenDue>[] = [
    {
      key: 'due',
      header: t('payments.account.columns.due'),
      wrap: 'anywhere',
      cell: (d) => {
        // min-w-36 (content of the old min-w-40 cell), no breaking inside the number: as the table was before (BUG-8 must not change the account page)
        const label = (
          <span className="inline-block min-w-36 [overflow-wrap:normal]">
            {dueLabel(d, (date) => t('payments.account.dueBefore', { date }), t('payments.account.advanceLabel'))}
          </span>
        );
        return linkBills && d.billId ? (
          <Link
            href={linkBills === 'mine' ? `/my-bills/${d.billId}` : `/bills/${d.billId}`}
            className="underline-offset-4 hover:underline"
          >
            {label}
          </Link>
        ) : (
          label
        );
      },
    },
    {
      key: 'dueDate',
      header: t('payments.account.columns.dueDate'),
      wrap: 'nowrap',
      stackOnSmall,
      stackLabel: true,
      cell: (d) => (d.dueDate ? formatDateOnly(d.dueDate) : ''),
    },
    {
      key: 'outstanding',
      align: 'right',
      header: t('payments.account.columns.outstanding'),
      wrap: 'nowrap',
      stackOnSmall,
      stackLabel: true,
      cell: (d) => formatInr(d.outstanding ?? '0'),
    },
    {
      key: 'status',
      header: t('payments.account.columns.status'),
      wrap: 'words',
      stackOnSmall,
      cell: (d) =>
        d.overdue ? (
          <span className="rounded-md bg-red-100 px-2 py-1 text-xs font-medium text-red-900">
            {t('payments.account.overdueTag')}
          </span>
        ) : (
          t(billPaymentStatusKey(d.paymentStatus))
        ),
    },
  ];
  return (
    <div data-testid="open-dues">
      <DataTable columns={columns} rows={dues} rowKey={(d) => `${d.kind}-${d.billId ?? d.dueDate}`} />
    </div>
  );
}
