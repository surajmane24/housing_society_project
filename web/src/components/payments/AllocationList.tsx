'use client';

import type { DueAllocation } from '@hsp/shared/api';
import { dueLabel, formatDateOnly, formatInr, isSettledInFull } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';

/** Which dues a payment pays and how much of each, each "(in full)" or "(₹x left)" (AC-3.2): the preview of the form and both lists of the receipt (design 6.2). */
export function AllocationList({
  rows,
  testId,
  showAfter = true,
}: {
  rows: DueAllocation[];
  testId?: string;
  showAfter?: boolean;
}) {
  const { t } = useTranslation();
  return (
    <Table data-testid={testId}>
      <TableHeader>
        <TableRow>
          <TableHead>{t('payments.allocation.due')}</TableHead>
          <TableHead className="text-right">{t('payments.allocation.amount')}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {rows.map((r, i) => (
          <TableRow key={`${r.kind}-${r.billId ?? r.duesBefore ?? i}`}>
            <TableCell className="[overflow-wrap:anywhere]">
              {dueLabel(
                r,
                (date) => t('payments.account.dueBefore', { date }),
                t('payments.account.advanceLabel'),
                t('payments.account.otherLabel'),
              )}
              {r.dueDate && r.kind !== 'ADVANCE' && r.kind !== 'OTHER' && (
                <span className="text-muted-foreground block text-xs">{formatDateOnly(r.dueDate)}</span>
              )}
            </TableCell>
            <TableCell className="text-right whitespace-nowrap">
              {formatInr(r.amount ?? '0')}
              {showAfter && r.kind !== 'ADVANCE' && r.kind !== 'OTHER' && (
                <span className="text-muted-foreground block text-xs" data-testid="allocation-left">
                  (
                  {isSettledInFull(r.outstandingAfter)
                    ? t('payments.allocation.inFull')
                    : t('payments.allocation.left', { amount: formatInr(r.outstandingAfter ?? '0') })}
                  )
                </span>
              )}
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}
