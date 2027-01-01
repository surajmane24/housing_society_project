'use client';

import { downloadPaymentsExport, useMe, usePayments, useWings, type PaymentListItem } from '@hsp/shared/api';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import { nextSort, useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { ExportButtons } from '@/components/documents/ExportButtons';
import type { Column } from '@/components/list/DataTable';
import { DateFilter, FilterBar, SearchFilter, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';

const NO_FILTER = { search: '', mode: '', status: '', wingId: '', receivedFrom: '', receivedTo: '' };

/** S-30: all payments with filters, newest receipt first, and the live total without reversed payments (AC-6.2). "Export" asks for the period first (F-012 AC-10.1). `initial`: the filters of a link. */
export function PaymentsListScreen({
  initial,
}: {
  initial?: Partial<Record<'status' | 'receivedFrom' | 'receivedTo', string>>;
}) {
  const { t } = useTranslation();
  const client = useHspClient();
  useMe(client);
  const list = useListState({ ...NO_FILTER, ...initial }, { base: NO_FILTER, defaultSort: 'receiptNumber,desc' });
  const payments = usePayments(client, list.query);
  const wings = useWings(client, { size: 100, sort: 'code,asc' });

  const columns: Column<PaymentListItem>[] = [
    {
      key: 'receipt',
      header: t('payments.columns.receipt'),
      sortField: 'receiptNumber',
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
    { key: 'flat', header: t('payments.columns.flat'), wrap: 'nowrap', stackOnSmall: true, cell: (p) => p.flatLabel },
    {
      key: 'receivedOn',
      header: t('payments.columns.receivedOn'),
      sortField: 'receivedOn',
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
    { key: 'payer', header: t('payments.columns.payer'), hideOnSmall: true, cell: (p) => p.receivedFrom },
    {
      key: 'reference',
      header: t('payments.columns.reference'),
      stackOnSmall: true,
      cell: (p) => <span className="[overflow-wrap:anywhere]">{p.reference ?? ''}</span>, // the cheque number for a cheque
    },
    {
      key: 'amount',
      header: t('payments.columns.amount'),
      sortField: 'amount',
      cell: (p) => <span className="block text-right whitespace-nowrap">{formatInr(p.amount ?? '0')}</span>,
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
    <div className="flex flex-col gap-4">
      <BillingTabs />
      <ListPage
        title={t('payments.title')}
        action={
          <ExportButtons
            excelOnly
            excelLabel={t('export.list')}
            what={{ ...list.filters, sort: list.sort }}
            download={(filters) => downloadPaymentsExport(client, filters)}
          />
        }
        filters={
          <>
            <FilterBar>
              <SearchFilter
                id="payments-search"
                label={t('payments.searchLabel')}
                placeholder={t('payments.searchPlaceholder')}
                value={list.filters.search}
                onChange={(v) => list.setFilter('search', v)}
              />
              <SelectFilter
                id="payments-mode"
                label={t('payments.filterMode')}
                value={list.filters.mode}
                options={['CASH', 'UPI', 'BANK_TRANSFER', 'CHEQUE'].map((m) => ({
                  value: m,
                  label: t(`payments.mode.${m}`),
                }))}
                onChange={(v) => list.setFilter('mode', v)}
              />
              <SelectFilter
                id="payments-status"
                label={t('payments.filterStatus')}
                value={list.filters.status}
                options={['RECORDED', 'REVERSED'].map((s) => ({ value: s, label: t(`payments.status.${s}`) }))}
                onChange={(v) => list.setFilter('status', v)}
              />
              <SelectFilter
                id="payments-wing"
                label={t('payments.filterWing')}
                value={list.filters.wingId}
                options={(wings.data?.items ?? []).map((w) => ({ value: w.id, label: w.code }))}
                onChange={(v) => list.setFilter('wingId', v)}
              />
              <DateFilter
                id="payments-from"
                label={t('payments.filterFrom')}
                value={list.filters.receivedFrom}
                onChange={(v) => list.setFilter('receivedFrom', v)}
              />
              <DateFilter
                id="payments-to"
                label={t('payments.filterTo')}
                value={list.filters.receivedTo}
                onChange={(v) => list.setFilter('receivedTo', v)}
              />
            </FilterBar>
            {payments.data && (
              <p className="text-muted-foreground text-sm" data-testid="payments-summary">
                {t('payments.summary', {
                  count: payments.data.liveCount ?? 0,
                  total: formatInr(payments.data.liveTotal ?? '0'),
                })}
              </p>
            )}
          </>
        }
        columns={columns}
        rowKey={(p) => p.id ?? ''}
        data={
          payments.data ? { items: payments.data.items ?? [], totalItems: payments.data.totalItems ?? 0 } : undefined
        }
        isPending={payments.isPending}
        isFetching={payments.isFetching}
        error={payments.error}
        onRetry={() => void payments.refetch()}
        page={list.page}
        size={list.size}
        onPage={list.setPage}
        hasFilters={list.hasFilters}
        onClearFilters={list.reset}
        sort={list.sort}
        onSort={(field) => list.setSort(nextSort(list.sort, field))}
        emptyText={t('payments.empty')}
        noMatchText={t('payments.noMatch')}
        loadFailedText={t('payments.loadFailed')}
      />
    </div>
  );
}
