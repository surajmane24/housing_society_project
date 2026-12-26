'use client';

import { downloadDuesExport, useDues, useMe, useWings, type DuesListItem } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { DUES_BANDS } from '@hsp/shared/constants';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import { nextSort, useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { ExportButtons } from '@/components/documents/ExportButtons';
import type { Column } from '@/components/list/DataTable';
import { FilterBar, SearchFilter, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { BulkReminderDialog } from '@/components/payments/BulkReminderDialog';
import { Button } from '@/components/ui/button';

const NO_FILTER = { search: '', view: '', wingId: '', overdueOnly: '', band: '' };

/**
 * S-27: pending dues of every flat: filters by view, wing, overdue and band, sorted by what is owed (F-005 US-6, AC-6.x). With "Overdue only" or
 * a band it is the defaulters list, and says so (F-012 AC-6.2, 6.4). `initial`: the filters of a link.
 */
export function DuesListScreen({ initial }: { initial?: Partial<Record<'view' | 'overdueOnly' | 'band', string>> }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const list = useListState({ ...NO_FILTER, ...initial }, { base: NO_FILTER, defaultSort: 'totalDues,desc' });
  const dues = useDues(client, list.query);
  const wings = useWings(client, { size: 100, sort: 'code,asc' });
  const advanceView = list.filters.view === 'ADVANCE';
  const defaulters = !advanceView && (list.filters.overdueOnly === 'true' || list.filters.band !== '');
  // F-010 S-41: reminders go to the flats of the list as filtered; the advance view has no dues to remind about.
  const canRemind = Boolean(me && hasPermission(me.permissions, 'DUES_REMIND')) && !advanceView;

  const columns: Column<DuesListItem>[] = [
    {
      key: 'flat',
      header: t('dues.columns.flat'),
      sortField: 'flatLabel',
      wrap: 'nowrap',
      cell: (d) => (
        <Link
          href={`/dues/${d.flatId}`}
          className="font-medium underline-offset-4 hover:underline"
          aria-label={t('dues.open', { flat: d.flatLabel })}
        >
          {d.flatLabel}
        </Link>
      ),
    },
    { key: 'owner', header: t('dues.columns.owner'), stackOnSmall: true, cell: (d) => d.primaryOwnerName ?? '' },
    ...(advanceView
      ? [
          {
            key: 'advance',
            header: t('dues.columns.advance'),
            sortField: 'advance',
            cell: (d: DuesListItem) => (
              <span className="block text-right whitespace-nowrap">{formatInr(d.advance ?? '0')}</span>
            ),
          },
        ]
      : [
          {
            key: 'opening',
            header: t('dues.columns.openingDues'),
            stackOnSmall: true,
            cell: (d: DuesListItem) => (
              <span className="block text-right whitespace-nowrap">{formatInr(d.openingDues ?? '0')}</span>
            ),
          },
          {
            key: 'bills',
            header: t('dues.columns.billsOutstanding'),
            stackOnSmall: true,
            cell: (d: DuesListItem) => (
              <span className="block text-right whitespace-nowrap">{formatInr(d.billsOutstanding ?? '0')}</span>
            ),
          },
          {
            key: 'total',
            header: t('dues.columns.total'),
            sortField: 'totalDues',
            cell: (d: DuesListItem) => (
              <span className="block text-right whitespace-nowrap">{formatInr(d.totalDues ?? '0')}</span>
            ),
          },
          {
            key: 'overdue',
            header: t('dues.columns.overdue'),
            sortField: 'overdueAmount',
            stackOnSmall: true,
            cell: (d: DuesListItem) => (
              <span className="block text-right whitespace-nowrap">{formatInr(d.overdueAmount ?? '0')}</span>
            ),
          },
          {
            key: 'oldest',
            header: t('dues.columns.oldest'),
            hideOnSmall: true,
            cell: (d: DuesListItem) => (d.oldestDueDate ? formatDateOnly(d.oldestDueDate) : ''),
          },
          {
            key: 'days',
            header: t('dues.columns.days'),
            sortField: 'daysOverdue',
            hideOnSmall: true,
            cell: (d: DuesListItem) => ((d.daysOverdue ?? 0) > 0 ? d.daysOverdue : ''),
          },
        ]),
  ];

  return (
    <div className="flex flex-col gap-4">
      <BillingTabs />
      <ListPage
        title={t(defaulters ? 'dues.overdueTitle' : 'dues.title')}
        action={
          <div className="flex flex-wrap gap-2">
            {canRemind && (
              <BulkReminderDialog
                filters={{
                  wingId: list.filters.wingId,
                  overdueOnly: list.filters.overdueOnly === 'true',
                  band: list.filters.band,
                  search: list.filters.search,
                }}
                trigger={<Button>{t('sendReminder.bulk.action')}</Button>}
              />
            )}
            <ExportButtons
              excelLabel={t('export.list')}
              what={{ ...list.filters, sort: list.sort }}
              download={(filters, format) => downloadDuesExport(client, filters, format)}
            />
          </div>
        }
        filters={
          <>
            {defaulters && <p className="text-muted-foreground text-sm">{t('dues.overdueNote')}</p>}
            <FilterBar>
              <SearchFilter
                id="dues-search"
                label={t('dues.searchLabel')}
                placeholder={t('dues.searchPlaceholder')}
                value={list.filters.search}
                onChange={(v) => list.setFilter('search', v)}
              />
              <SelectFilter
                id="dues-view"
                label={t('dues.filterView')}
                value={list.filters.view}
                options={['DUES', 'ADVANCE'].map((v) => ({ value: v, label: t(`dues.views.${v}`) }))}
                onChange={(v) => list.setFilter('view', v)}
              />
              <SelectFilter
                id="dues-wing"
                label={t('dues.filterWing')}
                value={list.filters.wingId}
                options={(wings.data?.items ?? []).map((w) => ({ value: w.id, label: w.code }))}
                onChange={(v) => list.setFilter('wingId', v)}
              />
              <SelectFilter
                id="dues-overdue"
                label={t('dues.overdueOnly')}
                value={list.filters.overdueOnly}
                options={[{ value: 'true', label: t('dues.overdueOnly') }]}
                onChange={(v) => list.setFilter('overdueOnly', v)}
              />
              <SelectFilter
                id="dues-band"
                label={t('dues.filterBand')}
                value={list.filters.band}
                options={DUES_BANDS.map((b) => ({ value: b, label: t(`dues.bands.${b}`) }))}
                onChange={(v) => list.setFilter('band', v)}
              />
            </FilterBar>
            {dues.data && (
              <p className="text-muted-foreground text-sm" data-testid="dues-summary">
                {t('dues.summary', {
                  count: dues.data.totalItems ?? 0,
                  dues: formatInr(dues.data.totalDues ?? '0'),
                  overdue: formatInr(dues.data.totalOverdue ?? '0'),
                  advance: formatInr(dues.data.totalAdvance ?? '0'),
                })}
              </p>
            )}
          </>
        }
        columns={columns}
        rowKey={(d) => d.flatId ?? ''}
        data={dues.data ? { items: dues.data.items ?? [], totalItems: dues.data.totalItems ?? 0 } : undefined}
        isPending={dues.isPending}
        isFetching={dues.isFetching}
        error={dues.error}
        onRetry={() => void dues.refetch()}
        page={list.page}
        size={list.size}
        onPage={list.setPage}
        hasFilters={list.hasFilters}
        onClearFilters={list.reset}
        sort={list.sort}
        onSort={(field) => list.setSort(nextSort(list.sort, field))}
        emptyText={t('dues.empty')}
        noMatchText={t('dues.noMatch')}
        loadFailedText={t('dues.loadFailed')}
      />
    </div>
  );
}
