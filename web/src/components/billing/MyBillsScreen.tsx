'use client';

import { useMyBills, type MyBillPage } from '@hsp/shared/api';
import { billLabel, formatDateOnly, formatInr } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillStatusBadge } from '@/components/billing/BillStatusBadge';
import { billPaymentColumns } from '@/components/billing/billPaymentColumns';
import type { Column } from '@/components/list/DataTable';
import { FilterBar, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';

type Row = NonNullable<MyBillPage['items']>[number];
const INITIAL = { flatId: '' };

/** S-26: the bills of my flats, newest first; the flat filter shows only when I have two or more flats (AC-13.1, 13.6). */
export function MyBillsScreen() {
  const { t } = useTranslation();
  const list = useListState(INITIAL);
  const bills = useMyBills(useHspClient(), list.query);
  const flats = bills.data?.flats ?? [];
  const columns: Column<Row>[] = [
    {
      key: 'number',
      header: t('billing.bills.columns.number'),
      wrap: 'nowrap',
      cell: (b) => (
        <Link
          href={`/my-bills/${b.id}`}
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
    ...billPaymentColumns<Row>(t),
  ];
  return (
    <ListPage
      title={t('billing.myBills.title')}
      filters={
        flats.length >= 2 ? (
          <FilterBar>
            <SelectFilter
              id="my-bills-flat"
              label={t('billing.myBills.flatFilter')}
              value={list.filters.flatId}
              options={flats.map((f) => ({ value: f.flatId ?? '', label: f.label ?? '' }))}
              onChange={(v) => list.setFilter('flatId', v)}
            />
          </FilterBar>
        ) : undefined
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
      emptyText={t('billing.myBills.empty')}
      noMatchText={t('billing.myBills.noMatch')}
      loadFailedText={t('billing.myBills.loadFailed')}
    />
  );
}
