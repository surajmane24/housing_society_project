'use client';

import { usePayments } from '@hsp/shared/api';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { Pagination } from '@/components/list/Pagination';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';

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
  return (
    <section className="flex flex-col gap-2" data-testid="flat-payments">
      <h2 className="text-lg font-semibold">{t('payments.account.paymentsTitle')}</h2>
      {payments.isPending ? (
        <p className="text-muted-foreground text-sm">{t('common.loading')}</p>
      ) : items.length === 0 ? (
        <p className="text-muted-foreground">{t('payments.account.noPayments')}</p>
      ) : (
        <>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t('payments.columns.receipt')}</TableHead>
                <TableHead>{t('payments.columns.receivedOn')}</TableHead>
                <TableHead>{t('payments.columns.mode')}</TableHead>
                <TableHead className="text-right">{t('payments.columns.amount')}</TableHead>
                <TableHead>{t('payments.columns.status')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((p) => (
                <TableRow key={p.id}>
                  <TableCell className="whitespace-nowrap">
                    <Link
                      href={`/payments/${p.id}`}
                      className="font-medium underline-offset-4 hover:underline"
                      aria-label={t('payments.open', { number: p.receiptNumber })}
                    >
                      {p.receiptNumber}
                    </Link>
                  </TableCell>
                  <TableCell className="whitespace-nowrap">
                    {p.receivedOn ? formatDateOnly(p.receivedOn) : ''}
                  </TableCell>
                  <TableCell>{p.mode ? t(`payments.mode.${p.mode}`) : ''}</TableCell>
                  <TableCell className="text-right whitespace-nowrap">{formatInr(p.amount ?? '0')}</TableCell>
                  <TableCell>{p.status ? t(`payments.status.${p.status}`) : ''}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
          {(payments.data?.totalItems ?? 0) > SIZE && (
            <Pagination page={page} size={SIZE} totalItems={payments.data?.totalItems ?? 0} onPage={setPage} />
          )}
        </>
      )}
    </section>
  );
}
