'use client';

import type { BillDetails } from '@hsp/shared/api';
import { billLineBasis, formatInr } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';

/** The lines of a bill: charge, how it was worked out, amount, and the total (AC-9.7, AC-12.2). Money is only formatted, never added up here. */
export function BillLinesTable({ lines, total }: { lines: NonNullable<BillDetails['lines']>; total: string }) {
  const { t } = useTranslation();
  return (
    <Table>
      <TableHeader>
        <TableRow>
          <TableHead>{t('billing.bill.head')}</TableHead>
          <TableHead>{t('billing.bill.basis')}</TableHead>
          <TableHead className="text-right">{t('billing.bill.amount')}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {lines.map((l) => (
          <TableRow key={l.lineNo}>
            <TableCell className="[overflow-wrap:anywhere]">
              {l.source === 'PENALTY' ? t('billing.bill.lateFeeLine') : l.headName}
            </TableCell>
            <TableCell className="whitespace-nowrap">
              {l.source === 'PENALTY' ? '' : billLineBasis(l, t('billing.fixed'))}
            </TableCell>
            <TableCell className="text-right whitespace-nowrap">{formatInr(l.amount ?? '0')}</TableCell>
          </TableRow>
        ))}
        <TableRow className="font-semibold">
          <TableCell colSpan={2}>{t('billing.bill.total')}</TableCell>
          <TableCell className="text-right whitespace-nowrap" data-testid="bill-total">
            {formatInr(total)}
          </TableCell>
        </TableRow>
      </TableBody>
    </Table>
  );
}
