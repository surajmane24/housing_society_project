'use client';

import type { BillDetails } from '@hsp/shared/api';
import { formatDateOnly, formatDateTime, formatInr } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';

/** The rule in words, the late bills the fee was charged for, and the waiver, if any (AC-7.x, 12.1). Amounts come from the server. */
export function LateFeeDetails({ bill }: { bill: BillDetails }) {
  const { t } = useTranslation();
  const rule = bill.lateFeeRule;
  const items = bill.lateFeeItems ?? [];
  const earlier = bill.earlierDuesAmount;
  const waiver = bill.lateFeeWaiver;
  return (
    <div className="flex flex-col gap-2" data-testid="late-fee-details">
      {rule && rule.method && rule.method !== 'OFF' && (
        <p className="text-muted-foreground text-sm" data-testid="late-fee-rule">
          {t(`billing.bill.lateFeeRule.${rule.method}`, {
            rate: rule.rate ?? '',
            amount: formatInr(rule.amount ?? '0'),
            grace: rule.graceDays ?? 0,
          })}
        </p>
      )}
      {(items.length > 0 || earlier) && (
        <>
          <h2 className="text-lg font-semibold">{t('billing.bill.lateFeeHow')}</h2>
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t('billing.bill.lateFeeBill')}</TableHead>
                <TableHead>{t('billing.bill.lateFeeDays')}</TableHead>
                <TableHead>{t('billing.bill.lateFeeCountedTo')}</TableHead>
                <TableHead className="text-right">{t('billing.bill.lateFeeAmount')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((i) => (
                <TableRow key={i.billNumber}>
                  <TableCell>{i.billNumber}</TableCell>
                  <TableCell>{rule?.method === 'FIXED_AMOUNT' ? '' : i.days}</TableCell>
                  <TableCell>{i.countedTo ? formatDateOnly(i.countedTo) : ''}</TableCell>
                  <TableCell className="text-right whitespace-nowrap">{formatInr(i.amount ?? '0')}</TableCell>
                </TableRow>
              ))}
              {/* the late bills this person may not see are one sum, without number, days or date (B-052) */}
              {earlier && (
                <TableRow data-testid="late-fee-earlier">
                  <TableCell colSpan={3} className="whitespace-normal">
                    {t('billing.bill.lateFeeEarlier')}
                  </TableCell>
                  <TableCell className="text-right whitespace-nowrap">{formatInr(earlier)}</TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
        </>
      )}
      {waiver && (
        <div data-testid="late-fee-waiver" className="text-sm">
          <p className="font-medium">{t('billing.bill.waived', { amount: formatInr(waiver.amount ?? '0') })}</p>
          <p className="text-muted-foreground [overflow-wrap:anywhere]">
            {t('billing.bill.waivedBy', {
              name: waiver.waivedByName ?? '',
              date: waiver.waivedAt ? formatDateTime(waiver.waivedAt) : '',
              reason: waiver.reason ?? '',
            })}
          </p>
        </div>
      )}
    </div>
  );
}
