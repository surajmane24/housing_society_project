'use client';

import { useChargeHeads, type ChargeHeadListItem } from '@hsp/shared/api';
import { formatMonth, rateText } from '@hsp/shared/format';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { FilterBar, SelectFilter } from '@/components/list/FilterBar';
import type { Column } from '@/components/list/DataTable';
import { ListPage } from '@/components/list/ListPage';
import { Badge } from '@/components/ui/badge';
import { buttonVariants } from '@/components/ui/button';

/** S-20: the charge heads with the rate of today and the next scheduled rate (AC-5.1). */
export function ChargeHeadsScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const [status, setStatus] = useState('');
  const heads = useChargeHeads(client, status === '' ? undefined : status === 'active');
  const words = {
    residential: t('billing.residential'),
    commercial: t('billing.commercial'),
    perUnit: t('billing.perUnit'),
  };
  const columns: Column<ChargeHeadListItem>[] = [
    {
      key: 'name',
      header: t('billing.heads.columns.name'),
      cell: (h) => (
        <Link
          href={`/billing/heads/${h.id}`}
          className="font-medium underline-offset-4 hover:underline"
          aria-label={t('billing.heads.open', { name: h.name })}
        >
          {h.name}
        </Link>
      ),
    },
    {
      key: 'method',
      header: t('billing.heads.columns.method'),
      stackOnSmall: true,
      cell: (h) => (h.method ? t(`billing.method.${h.method}`) : ''),
    },
    {
      key: 'rate',
      header: t('billing.heads.columns.rate'),
      stackOnSmall: true,
      cell: (h) => rateText(h.currentRate, words),
    },
    {
      key: 'applies',
      header: t('billing.heads.columns.appliesTo'),
      stackOnSmall: true,
      cell: (h) => (
        <span>
          {h.appliesTo ? t(`billing.appliesTo.${h.appliesTo}`) : ''}
          {h.appliesTo === 'SELECTED_FLATS' &&
            ` (${t('billing.heads.selectedCount', { count: h.selectedFlatCount ?? 0 })})`}
        </span>
      ),
    },
    {
      key: 'next',
      header: t('billing.heads.columns.next'),
      stackOnSmall: true,
      cell: (h) =>
        h.nextRate?.effectiveFrom
          ? t('billing.heads.nextRate', {
              month: formatMonth(h.nextRate.effectiveFrom),
              rates: rateText(h.nextRate, words),
            })
          : '',
    },
    {
      key: 'status',
      header: t('billing.heads.columns.status'),
      cell: (h) =>
        h.active ? (
          <Badge>{t('billing.heads.active')}</Badge>
        ) : (
          <Badge variant="secondary">{t('billing.heads.inactive')}</Badge>
        ),
    },
  ];
  const data = heads.data ? { items: heads.data.items, totalItems: heads.data.totalItems } : undefined;
  return (
    <div className="flex flex-col gap-4">
      <BillingTabs />
      <ListPage
        title={t('billing.heads.title')}
        action={
          <Link href="/billing/heads/new" className={buttonVariants()}>
            {t('billing.heads.add')}
          </Link>
        }
        filters={
          <FilterBar>
            <SelectFilter
              id="heads-status"
              label={t('billing.heads.filterStatus')}
              value={status}
              options={[
                { value: 'active', label: t('billing.heads.active') },
                { value: 'inactive', label: t('billing.heads.inactive') },
              ]}
              onChange={setStatus}
            />
          </FilterBar>
        }
        columns={columns}
        rowKey={(h) => h.id ?? ''}
        data={data}
        isPending={heads.isPending}
        isFetching={heads.isFetching}
        error={heads.error}
        onRetry={() => void heads.refetch()}
        page={0}
        size={100}
        onPage={() => undefined}
        hasFilters={status !== ''}
        onClearFilters={() => setStatus('')}
        emptyText={t('billing.heads.empty')}
        noMatchText={t('billing.heads.noMatch')}
        loadFailedText={t('billing.heads.loadFailed')}
      />
    </div>
  );
}
