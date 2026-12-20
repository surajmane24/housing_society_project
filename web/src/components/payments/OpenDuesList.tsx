'use client';

import type { OpenDue } from '@hsp/shared/api';
import { dueLabel, formatDateOnly, formatInr } from '@hsp/shared/format';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';

/** The open dues of a flat, oldest first, with the overdue ones marked. Used by the flat account and by My dues (`linkBills="mine"` links to My bills). */
export function OpenDuesList({ dues, linkBills = false }: { dues: OpenDue[]; linkBills?: boolean | 'mine' }) {
  const { t } = useTranslation();
  return (
    <Table data-testid="open-dues">
      <TableHeader>
        <TableRow>
          <TableHead>{t('payments.account.columns.due')}</TableHead>
          <TableHead>{t('payments.account.columns.dueDate')}</TableHead>
          <TableHead className="text-right">{t('payments.account.columns.outstanding')}</TableHead>
          <TableHead>{t('payments.account.columns.status')}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {dues.map((d, i) => {
          const label = dueLabel(
            d,
            (date) => t('payments.account.dueBefore', { date }),
            t('payments.account.advanceLabel'),
          );
          return (
            <TableRow key={`${d.kind}-${d.billId ?? i}`}>
              <TableCell className="min-w-40 [overflow-wrap:normal]">
                {linkBills && d.billId ? (
                  <Link
                    href={linkBills === 'mine' ? `/my-bills/${d.billId}` : `/bills/${d.billId}`}
                    className="underline-offset-4 hover:underline"
                  >
                    {label}
                  </Link>
                ) : (
                  label
                )}
              </TableCell>
              <TableCell className="whitespace-nowrap">{d.dueDate ? formatDateOnly(d.dueDate) : ''}</TableCell>
              <TableCell className="text-right whitespace-nowrap">{formatInr(d.outstanding ?? '0')}</TableCell>
              <TableCell>
                {d.overdue ? (
                  <span className="rounded-md bg-red-100 px-2 py-1 text-xs font-medium text-red-900">
                    {t('payments.account.overdueTag')}
                  </span>
                ) : null}
              </TableCell>
            </TableRow>
          );
        })}
      </TableBody>
    </Table>
  );
}
