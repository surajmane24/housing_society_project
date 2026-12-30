'use client';

import {
  FLAT_TYPES,
  FLAT_USES,
  OCCUPANCIES,
  useExportFlats,
  useFlats,
  useMe,
  useWings,
  type FlatListItem,
} from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { exportProblemText, formatArea } from '@hsp/shared/format';
import { nextSort, useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { FormAlert } from '@/components/form/FormAlert';
import { Button, buttonVariants } from '@/components/ui/button';
import { saveDownload } from '@/lib/saveDownload';
import { useHspClient } from '@/app/providers';
import { FilterBar, SearchFilter, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import type { Column } from '@/components/list/DataTable';
import { Badge } from '@/components/ui/badge';

const INITIAL = { search: '', wingId: '', type: '', use: '', occupancy: '' };

/** S-12: the flats with search and filters (AC-4.4). Occupancy, owners and tenants come with the households (slice B). */
export function FlatsListScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const list = useListState(INITIAL, { defaultSort: 'label,asc' });
  const flats = useFlats(client, list.query);
  const wings = useWings(client, { size: 100, sort: 'code,asc' });
  const canEdit = Boolean(me && hasPermission(me.permissions, 'FLATS_EDIT'));
  const canImport = Boolean(me && hasPermission(me.permissions, 'FLATS_IMPORT'));
  const canExport = Boolean(me && hasPermission(me.permissions, 'FLATS_EXPORT'));
  const exporter = useExportFlats(client);

  const columns: Column<FlatListItem>[] = [
    {
      key: 'flat',
      header: t('flats.columns.flat'),
      sortField: 'label',
      wrap: 'nowrap',
      cell: (f) => (
        <Link
          href={`/flats/${f.id}`}
          className="font-medium underline-offset-4 hover:underline"
          aria-label={t('flats.open', { label: f.label })}
        >
          {f.label}
        </Link>
      ),
    },
    {
      key: 'floor',
      header: t('flats.columns.floor'),
      sortField: 'floor',
      stackOnSmall: true,
      stackLabel: true,
      wrap: 'nowrap',
      cell: (f) => f.floor,
    },
    {
      key: 'type',
      header: t('flats.columns.type'),
      sortField: 'type',
      stackOnSmall: true,
      cell: (f) => t(`structure.flatType.${f.type}`),
    },
    {
      key: 'use',
      header: t('flats.columns.use'),
      stackOnSmall: true,
      stackLabel: true,
      cell: (f) => t(`structure.flatUse.${f.use}`),
    },
    {
      key: 'area',
      header: t('flats.columns.area'),
      sortField: 'area',
      stackOnSmall: true,
      cell: (f) => <span className="whitespace-nowrap">{formatArea(f.area)}</span>,
    },
    {
      key: 'owner',
      header: t('flats.columns.owner'),
      stackOnSmall: true,
      stackLabel: true,
      cell: (f) => f.primaryOwnerName ?? '',
    },
    {
      key: 'tenant',
      header: t('flats.columns.tenant'),
      stackOnSmall: true,
      stackLabel: true,
      cell: (f) => f.tenantName ?? '',
    },
    {
      key: 'occupancy',
      header: t('flats.columns.occupancy'),
      stackOnSmall: true,
      stackLabel: true,
      cell: (f) => (
        <span className="flex flex-wrap items-center gap-2">
          {t(`structure.occupancy.${f.occupancy}`)}
          {f.agreementExpired && <Badge variant="destructive">{t('flats.agreementExpired')}</Badge>}
        </span>
      ),
    },
  ];

  const noWings = wings.data && wings.data.totalItems === 0;
  return (
    <ListPage
      title={t('flats.title')}
      action={
        canEdit || canImport || canExport ? (
          <div className="flex flex-wrap gap-2">
            {canExport && (
              <Button
                variant="outline"
                disabled={exporter.isPending}
                onClick={() => exporter.mutate({ ...list.filters }, { onSuccess: saveDownload })}
              >
                {exporter.isPending ? t('flats.exporting') : t('flats.export')}
              </Button>
            )}
            {canImport && (
              <Link href="/flats/import" className={buttonVariants({ variant: 'outline' })}>
                {t('flats.import')}
              </Link>
            )}
            {canEdit &&
              (noWings ? (
                <Link href="/wings" className={buttonVariants({ variant: 'outline' })}>
                  {t('flats.goToWings')}
                </Link>
              ) : (
                <Link href="/flats/new" className={buttonVariants()}>
                  {t('flats.add')}
                </Link>
              ))}
          </div>
        ) : undefined
      }
      filters={
        <>
          {exporter.error && <FormAlert>{exportProblemText(exporter.error, t)}</FormAlert>}
          <FilterBar>
            <SearchFilter
              id="flats-search"
              label={t('flats.searchLabel')}
              placeholder={t('flats.searchPlaceholder')}
              value={list.filters.search}
              onChange={(v) => list.setFilter('search', v)}
            />
            <SelectFilter
              id="flats-wing"
              label={t('flats.filterWing')}
              value={list.filters.wingId}
              options={(wings.data?.items ?? []).map((w) => ({ value: w.id, label: w.code }))}
              onChange={(v) => list.setFilter('wingId', v)}
            />
            <SelectFilter
              id="flats-type"
              label={t('flats.filterType')}
              value={list.filters.type}
              options={FLAT_TYPES.map((x) => ({ value: x, label: t(`structure.flatType.${x}`) }))}
              onChange={(v) => list.setFilter('type', v)}
            />
            <SelectFilter
              id="flats-occupancy"
              label={t('flats.filterOccupancy')}
              value={list.filters.occupancy}
              options={OCCUPANCIES.map((x) => ({ value: x, label: t(`structure.occupancy.${x}`) }))}
              onChange={(v) => list.setFilter('occupancy', v)}
            />
            <SelectFilter
              id="flats-use"
              label={t('flats.filterUse')}
              value={list.filters.use}
              options={FLAT_USES.map((x) => ({ value: x, label: t(`structure.flatUse.${x}`) }))}
              onChange={(v) => list.setFilter('use', v)}
            />
          </FilterBar>
        </>
      }
      columns={columns}
      rowKey={(f) => f.id}
      data={flats.data}
      isPending={flats.isPending}
      isFetching={flats.isFetching}
      error={flats.error}
      onRetry={() => void flats.refetch()}
      sort={list.sort}
      onSort={(field) => list.setSort(nextSort(list.sort, field))}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={list.hasFilters}
      onClearFilters={list.reset}
      emptyText={noWings ? t('flats.noWings') : t('flats.empty')}
      noMatchText={t('flats.noMatch')}
      loadFailedText={t('flats.loadFailed')}
    />
  );
}
