'use client';

import { usePayments, type PaymentPage } from '@hsp/shared/api';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { type Column, DataTable } from '@/components/list/DataTable';
import { LoadFailed } from '@/components/list/Loaded';
import { Pagination } from '@/components/list/Pagination';

type Row = NonNullable<PaymentPage['items']>[number];
const SIZE = 10;

/**
 * The payments of one flat on its account, newest receipt first, reversed ones included with their status, each opening its receipt (AC-9.4).
 * It is the same query as the payments list (`usePayments` with the flat as the filter); more than {@link SIZE} payments are shown on pages
 * with Previous and Next.
 */
export function FlatPayments({ flatId }: { flatId: string }) {
  const { t } = useTranslation();
  const [page, setPage] = useState(0);
  const payments = usePayments(useHspClient(), { flatId, page, size: SIZE, sort: 'receiptNumber,desc' });
  const items = payments.data?.items ?? [];
  // B-129: on a phone everything but the receipt and the amount stands under the receipt number
  const columns: Column<Row>[] = [
    {
      key: 'receipt',
      header: t('payments.columns.receipt'),
      wrap: 'nowrap',
      cell: (p) => (
        <Link
          href={`/payments/${p.id}`}
          className="font-medium underline-offset-4 hover:underline"
          aria-label={t('payments.open', { number: p.receiptNumber })}
        >
          {p.receiptNumber}
        </Link>
      ),
    },
    {
      key: 'receivedOn',
      header: t('payments.columns.receivedOn'),
      wrap: 'nowrap',
      stackOnSmall: true,
      cell: (p) => (p.receivedOn ? formatDateOnly(p.receivedOn) : ''),
    },
    {
      key: 'mode',
      header: t('payments.columns.mode'),
      stackOnSmall: true,
      cell: (p) => (p.mode ? t(`payments.mode.${p.mode}`) : ''),
    },
    {
      key: 'amount',
      header: t('payments.columns.amount'),
      align: 'right',
      wrap: 'nowrap',
      cell: (p) => formatInr(p.amount ?? '0'),
    },
    {
      key: 'status',
      header: t('payments.columns.status'),
      wrap: 'words',
      stackOnSmall: true,
      cell: (p) => (p.status ? t(`payments.status.${p.status}`) : ''),
    },
  ];
  return (
    <section className="flex flex-col gap-2" data-testid="flat-payments">
      <h2 className="text-lg font-semibold">{t('payments.account.paymentsTitle')}</h2>
      {payments.isPending ? (
        <p className="text-muted-foreground text-sm">{t('common.loading')}</p>
      ) : payments.isError && !payments.data ? (
        <LoadFailed error={payments.error} text={t('payments.loadFailed')} onRetry={() => void payments.refetch()} />
      ) : items.length === 0 ? (
        <p className="text-muted-foreground">{t('payments.account.noPayments')}</p>
      ) : (
        <>
          <DataTable columns={columns} rows={items} rowKey={(p) => p.id ?? ''} />
          {(payments.data?.totalItems ?? 0) > SIZE && (
            <Pagination page={page} size={SIZE} totalItems={payments.data?.totalItems ?? 0} onPage={setPage} />
          )}
        </>
      )}
    </section>
  );
}
