'use client';

import { useCharges, useMe, type OneTimeChargeListItem } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import { nextSort, useListState } from '@hsp/shared/list';
import { CHARGE_CATEGORIES, CHARGE_LIMITS } from '@hsp/shared/validation';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { ChargeStatusBadge } from '@/components/billing/ChargeStatusBadge';
import type { Column } from '@/components/list/DataTable';
import { DateFilter, FilterBar, SearchFilter, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { buttonVariants } from '@/components/ui/button';

const INITIAL = { search: '', category: '', chargeDateFrom: '', chargeDateTo: '' };

/** S-42: the one-time charges, newest first, with filters by category, charge date and title (F-006 AC-4.1). */
export function OneTimeChargesScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const list = useListState(INITIAL);
  const charges = useCharges(client, list.query);
  const canManage = Boolean(me && hasPermission(me.permissions, 'BILLING_MANAGE'));
  const label = (field: string) => t(`billing.charges.fields.${field}`);

  const columns: Column<OneTimeChargeListItem>[] = [
    {
      key: 'title',
      header: label('title'),
      sortField: 'title',
      cell: (c) => (
        <Link
          href={`/billing/charges/${c.id}`}
          className="font-medium underline-offset-4 hover:underline"
          aria-label={t('billing.charges.open', { title: c.title })}
        >
          {c.title}
        </Link>
      ),
    },
    {
      key: 'category',
      header: label('category'),
      stackOnSmall: true,
      cell: (c) => (c.category ? t(`billing.chargeCategory.${c.category}`) : ''),
    },
    {
      key: 'chargeDate',
      header: label('chargeDate'),
      sortField: 'chargeDate',
      wrap: 'nowrap',
      stackOnSmall: true,
      stackLabel: true,
      cell: (c) => (c.chargeDate ? formatDateOnly(c.chargeDate) : ''),
    },
    {
      key: 'dueDate',
      header: label('dueDate'),
      sortField: 'dueDate',
      wrap: 'nowrap',
      stackOnSmall: true,
      stackLabel: true,
      cell: (c) => (c.dueDate ? formatDateOnly(c.dueDate) : ''),
    },
    {
      key: 'flats',
      header: label('flats'),
      align: 'right',
      stackOnSmall: true,
      stackLabel: true,
      cell: (c) => c.flatCount ?? 0,
    },
    {
      key: 'total',
      header: label('total'),
      sortField: 'total',
      align: 'right',
      wrap: 'nowrap',
      cell: (c) => formatInr(c.total ?? '0'),
    },
    { key: 'status', header: label('status'), cell: (c) => <ChargeStatusBadge status={c.status} /> },
    {
      key: 'issuedBy',
      header: label('issuedBy'),
      stackOnSmall: true,
      stackLabel: true,
      cell: (c) => c.issuedByName ?? '',
    },
  ];

  return (
    <div className="flex flex-col gap-4">
      <BillingTabs />
      <ListPage
        title={t('billing.charges.title')}
        action={
          canManage ? (
            <Link href="/billing/charges/new" className={buttonVariants()}>
              {t('billing.charges.new')}
            </Link>
          ) : undefined
        }
        filters={
          <FilterBar>
            <SearchFilter
              id="charges-search"
              label={t('billing.charges.searchLabel')}
              placeholder={t('billing.charges.searchPlaceholder')}
              maxLength={CHARGE_LIMITS.titleMax}
              value={list.filters.search}
              onChange={(v) => list.setFilter('search', v)}
            />
            <SelectFilter
              id="charges-category"
              label={t('billing.charges.filterCategory')}
              value={list.filters.category}
              options={CHARGE_CATEGORIES.map((c) => ({ value: c, label: t(`billing.chargeCategory.${c}`) }))}
              onChange={(v) => list.setFilter('category', v)}
            />
            <DateFilter
              id="charges-from"
              label={t('billing.charges.from')}
              value={list.filters.chargeDateFrom}
              onChange={(v) => list.setFilter('chargeDateFrom', v)}
            />
            <DateFilter
              id="charges-to"
              label={t('billing.charges.to')}
              value={list.filters.chargeDateTo}
              onChange={(v) => list.setFilter('chargeDateTo', v)}
            />
          </FilterBar>
        }
        columns={columns}
        rowKey={(c) => c.id ?? ''}
        data={charges.data}
        isPending={charges.isPending}
        isFetching={charges.isFetching}
        error={charges.error}
        onRetry={() => void charges.refetch()}
        page={list.page}
        size={list.size}
        onPage={list.setPage}
        hasFilters={list.hasFilters}
        onClearFilters={list.reset}
        sort={list.sort}
        onSort={(field) => list.setSort(nextSort(list.sort, field))}
        emptyText={t('billing.charges.empty')}
        noMatchText={t('billing.charges.noMatch')}
        loadFailedText={t('billing.charges.loadFailed')}
      />
    </div>
  );
}
