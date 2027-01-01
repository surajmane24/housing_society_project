'use client';

import {
  describeBillingError,
  useBills,
  useCancelBillMonth,
  useCharge,
  useFlat,
  useMe,
  useWings,
  type BillListItem,
} from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import {
  addMonths,
  billLabel,
  currentMonthIst,
  formatDateOnly,
  formatInr,
  formatMonth,
  monthRange,
} from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import { cancelMonthSchema } from '@hsp/shared/validation';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { BillStatusBadge } from '@/components/billing/BillStatusBadge';
import { billPaymentColumns } from '@/components/billing/billPaymentColumns';
import { CancelBillsDialog } from '@/components/billing/CancelBillsDialog';
import { FormAlert } from '@/components/form/FormAlert';
import type { Column } from '@/components/list/DataTable';
import { DateFilter, FilterBar, SearchFilter, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { Button } from '@/components/ui/button';

const NO_FILTER = {
  search: '',
  month: '',
  wingId: '',
  status: '',
  paymentStatus: '',
  overdue: '',
  flatId: '',
  kind: '',
  chargeId: '',
  billDateFrom: '',
  billDateTo: '',
};

/**
 * S-24: the bills of the society with filters, the live total, and "Cancel all bills of <month>" (AC-11.3, 12.1, 12.5). One-time bills are in it
 * with their title; `initialChargeId` shows the bills of one one-time charge ("Show bills" of S-44, F-006 AC-4.2, 4.3).
 * `link`: the filters of a figure of the dashboard; Billed is a sum by bill date, not by billing month (F-012 AC-4.3).
 */
export function BillsListScreen({
  initialMonth = '',
  initialFlatId = '',
  initialChargeId = '',
  link = {},
}: {
  initialMonth?: string | undefined;
  initialFlatId?: string | undefined;
  initialChargeId?: string | undefined;
  link?: Partial<Record<'status' | 'kind' | 'billDateFrom' | 'billDateTo', string>>;
}) {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const list = useListState(
    { ...NO_FILTER, ...link, month: initialMonth, flatId: initialFlatId, chargeId: initialChargeId },
    { base: NO_FILTER },
  );
  const bills = useBills(client, list.query);
  const wings = useWings(client, { size: 100, sort: 'code,asc' });
  const flat = useFlat(client, list.filters.flatId, list.filters.flatId !== '');
  const charge = useCharge(client, list.filters.chargeId, list.filters.chargeId !== '');
  const cancelMonth = useCancelBillMonth(client);
  const [done, setDone] = useState<{ count: number; month: string } | null>(null);
  const canManage = Boolean(me && hasPermission(me.permissions, 'BILLING_MANAGE'));
  const current = currentMonthIst();
  const months = monthRange(addMonths(current, -24), addMonths(current, 1)).reverse();
  if (initialMonth && !months.includes(initialMonth)) months.push(initialMonth);
  const month = list.filters.month;

  const columns: Column<BillListItem>[] = [
    {
      key: 'number',
      header: t('billing.bills.columns.number'),
      wrap: 'nowrap',
      cell: (b) => (
        <Link
          href={`/bills/${b.id}`}
          className="font-medium underline-offset-4 hover:underline"
          aria-label={t('billing.bills.open', { number: b.billNumber })}
        >
          {b.billNumber}
        </Link>
      ),
    },
    {
      key: 'flat',
      header: t('billing.bills.columns.flat'),
      wrap: 'nowrap',
      stackOnSmall: true,
      cell: (b) => b.flatLabel,
    },
    {
      key: 'billedTo',
      header: t('billing.bills.columns.billedTo'),
      stackOnSmall: true,
      cell: (b) => ((b.billedTo ?? []).length > 0 ? b.billedTo?.join(', ') : t('billing.ownerNotRecorded')),
    },
    {
      key: 'month',
      header: t('billing.bills.columns.month'),
      stackOnSmall: true,
      cell: (b) => billLabel(b),
    },
    {
      key: 'total',
      header: t('billing.bills.columns.total'),
      cell: (b) => <span className="block text-right whitespace-nowrap">{formatInr(b.total ?? '0')}</span>,
    },
    {
      key: 'due',
      header: t('billing.bills.columns.due'),
      wrap: 'nowrap',
      stackOnSmall: true,
      stackLabel: true,
      cell: (b) => (b.dueDate ? formatDateOnly(b.dueDate) : ''),
    },
    { key: 'status', header: t('billing.bills.columns.status'), cell: (b) => <BillStatusBadge status={b.status} /> },
    ...billPaymentColumns<BillListItem>(t),
  ];

  return (
    <div className="flex flex-col gap-4">
      <BillingTabs />
      {done && (
        <FormAlert tone="info">
          {t('billing.bills.monthCancelled', { count: done.count, month: formatMonth(done.month) })}
        </FormAlert>
      )}
      <ListPage
        title={t('billing.bills.title')}
        action={
          canManage && month !== '' ? (
            <CancelBillsDialog
              trigger={
                <Button variant="outline">{t('billing.bills.cancelMonth', { month: formatMonth(month) })}</Button>
              }
              title={t('billing.bills.cancelMonthTitle', { month: formatMonth(month) })}
              text={t('billing.bills.cancelMonthText', { month: formatMonth(month) })}
              confirmLabel={t('billing.bills.cancelMonthConfirm')}
              typed={{ label: t('billing.bills.typeMonth'), schema: cancelMonthSchema(formatMonth(month)) }}
              describe={(e) => describeBillingError(e, t)}
              onConfirm={async (reason) => {
                const r = await cancelMonth.mutateAsync({ month, confirmMonth: month, reason });
                setDone({ count: r.cancelled ?? 0, month });
              }}
            />
          ) : undefined
        }
        filters={
          <>
            {list.filters.flatId !== '' && (
              <div className="flex items-center gap-2">
                <span className="bg-secondary rounded-md px-2 py-1 text-sm" data-testid="flat-chip">
                  {t('billing.bills.flatChip', { label: flat.data?.label ?? bills.data?.items?.[0]?.flatLabel ?? '' })}
                </span>
                <Button variant="outline" size="sm" onClick={() => list.setFilter('flatId', '')}>
                  {t('billing.bills.removeChip')}
                </Button>
              </div>
            )}
            {list.filters.chargeId !== '' && (
              <div className="flex flex-wrap items-center gap-2">
                <span
                  className="bg-secondary rounded-md px-2 py-1 text-sm [overflow-wrap:anywhere]"
                  data-testid="charge-chip"
                >
                  {t('billing.bills.chargeChip', { title: charge.data?.title ?? '' })}
                </span>
                <Button variant="outline" size="sm" onClick={() => list.setFilter('chargeId', '')}>
                  {t('billing.bills.removeChargeChip')}
                </Button>
              </div>
            )}
            <FilterBar>
              <SearchFilter
                id="bills-search"
                label={t('billing.bills.searchLabel')}
                placeholder={t('billing.bills.searchPlaceholder')}
                value={list.filters.search}
                onChange={(v) => list.setFilter('search', v)}
              />
              <SelectFilter
                id="bills-month"
                label={t('billing.bills.filterMonth')}
                value={month}
                options={months.map((m) => ({ value: m, label: formatMonth(m) }))}
                onChange={(v) => list.setFilter('month', v)}
              />
              <SelectFilter
                id="bills-kind"
                label={t('billing.bills.filterKind')}
                value={list.filters.kind}
                options={['MONTHLY', 'ONE_TIME'].map((k) => ({ value: k, label: t(`billing.kind.${k}`) }))}
                onChange={(v) => list.setFilter('kind', v)}
              />
              <SelectFilter
                id="bills-wing"
                label={t('billing.bills.filterWing')}
                value={list.filters.wingId}
                options={(wings.data?.items ?? []).map((w) => ({ value: w.id, label: w.code }))}
                onChange={(v) => list.setFilter('wingId', v)}
              />
              <SelectFilter
                id="bills-payment"
                label={t('billing.bills.filterPayment')}
                value={list.filters.paymentStatus}
                options={['UNPAID', 'PARTLY_PAID', 'PAID'].map((s) => ({
                  value: s,
                  label: t(`payments.billStatus.${s}`),
                }))}
                onChange={(v) => list.setFilter('paymentStatus', v)}
              />
              <SelectFilter
                id="bills-overdue"
                label={t('dues.overdueOnly')}
                value={list.filters.overdue}
                options={[{ value: 'true', label: t('dues.overdueOnly') }]}
                onChange={(v) => list.setFilter('overdue', v)}
              />
              <SelectFilter
                id="bills-status"
                label={t('billing.bills.filterStatus')}
                value={list.filters.status}
                options={['ISSUED', 'CANCELLED'].map((s) => ({ value: s, label: t(`billing.status.${s}`) }))}
                onChange={(v) => list.setFilter('status', v)}
              />
              <DateFilter
                id="bills-date-from"
                label={t('billing.bills.filterDateFrom')}
                value={list.filters.billDateFrom}
                onChange={(v) => list.setFilter('billDateFrom', v)}
              />
              <DateFilter
                id="bills-date-to"
                label={t('billing.bills.filterDateTo')}
                value={list.filters.billDateTo}
                onChange={(v) => list.setFilter('billDateTo', v)}
              />
            </FilterBar>
            {bills.data && (
              <p className="text-muted-foreground text-sm" data-testid="bills-summary">
                {t('billing.bills.summaryDues', {
                  count: bills.data.totalItems ?? 0,
                  total: formatInr(bills.data.liveTotal ?? '0'),
                  outstanding: formatInr(bills.data.outstandingTotal ?? '0'),
                })}
              </p>
            )}
          </>
        }
        columns={columns}
        rowKey={(b) => b.id ?? ''}
        data={bills.data ? { items: bills.data.items ?? [], totalItems: bills.data.totalItems ?? 0 } : undefined}
        isPending={bills.isPending}
        isFetching={bills.isFetching}
        error={bills.error}
        onRetry={() => void bills.refetch()}
        page={list.page}
        size={list.size}
        onPage={list.setPage}
        hasFilters={list.hasFilters}
        onClearFilters={list.reset}
        emptyText={t('billing.bills.empty')}
        noMatchText={t('billing.bills.noMatch')}
        loadFailedText={t('billing.bills.loadFailed')}
      />
    </div>
  );
}
