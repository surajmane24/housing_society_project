'use client';

import { describeError, useMyDues, useMyPayments, type MyPaymentPage } from '@hsp/shared/api';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import type { Column } from '@/components/list/DataTable';
import { FilterBar, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { OpenDuesList } from '@/components/payments/OpenDuesList';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { FormAlert } from '@/components/form/FormAlert';

type Row = NonNullable<MyPaymentPage['items']>[number];
const INITIAL = { flatId: '' };

/**
 * S-33: what my flats owe and the payments I may see (F-005 US-15). An owner sees total, overdue, advance, opening dues and the open
 * dues; a tenant only the bills of his time. The server decides what is shown; this screen only draws it.
 */
export function MyDuesScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const dues = useMyDues(client);
  const list = useListState(INITIAL);
  const payments = useMyPayments(client, list.query);
  const flats = payments.data?.flats ?? [];

  const columns: Column<Row>[] = [
    {
      key: 'receipt',
      header: t('payments.columns.receipt'),
      wrap: 'nowrap',
      cell: (p) => (
        <Link
          href={`/my-payments/${p.id}`}
          className="font-medium underline-offset-4 hover:underline"
          aria-label={t('myDues.openPayment', { number: p.receiptNumber })}
        >
          {p.receiptNumber}
        </Link>
      ),
    },
    { key: 'flat', header: t('payments.columns.flat'), wrap: 'nowrap', stackOnSmall: true, cell: (p) => p.flatLabel },
    {
      key: 'receivedOn',
      header: t('payments.columns.receivedOn'),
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
    {
      key: 'amount',
      header: t('payments.columns.amount'),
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
    <div className="flex flex-col gap-6">
      <section className="flex flex-col gap-4" aria-labelledby="my-dues-title">
        <h1 id="my-dues-title" className="text-2xl font-semibold">
          {t('myDues.title')}
        </h1>
        {dues.isPending && <p className="text-muted-foreground">{t('common.loading')}</p>}
        {dues.isError && <FormAlert>{describeError(dues.error, t) || t('myDues.loadFailed')}</FormAlert>}
        {dues.data && (dues.data.flats ?? []).length === 0 && <p>{t('myDues.noFlat')}</p>}
        {(dues.data?.flats ?? []).map((f) => {
          const owner = f.relation === 'OWNER';
          return (
            <Card key={f.flatId} data-testid={`my-dues-${f.flatLabel}`}>
              <CardHeader>
                <CardTitle>
                  {t('myDues.flatTitle', { flat: f.flatLabel })}{' '}
                  <span className="text-muted-foreground text-sm font-normal">
                    {owner ? t('myDues.ownerTag') : t('myDues.tenantTag')}
                  </span>
                </CardTitle>
              </CardHeader>
              <CardContent className="flex flex-col gap-3">
                <dl className="grid grid-cols-2 gap-2 sm:grid-cols-4">
                  <Figure label={t('myDues.totalDues')} value={f.totalDues} testId="my-total" />
                  <Figure label={t('myDues.overdue')} value={f.overdueAmount} testId="my-overdue" />
                  {typeof f.advance === 'string' && (
                    <Figure label={t('myDues.advance')} value={f.advance} testId="my-advance" />
                  )}
                  {typeof f.openingDues === 'string' && (
                    <Figure label={t('myDues.openingDues')} value={f.openingDues} testId="my-opening" />
                  )}
                </dl>
                {(f.dues ?? []).length === 0 ? (
                  <p data-testid="my-no-dues">{t('myDues.noDues')}</p>
                ) : (
                  <OpenDuesList dues={f.dues ?? []} linkBills="mine" />
                )}
                <p className="text-muted-foreground text-xs">
                  {owner ? t('myDues.ownerNote') : t('myDues.tenantNote')}
                </p>
              </CardContent>
            </Card>
          );
        })}
      </section>
      <ListPage
        title={t('myDues.paymentsTitle')}
        filters={
          flats.length >= 2 ? (
            <FilterBar>
              <SelectFilter
                id="my-payments-flat"
                label={t('myDues.flatFilter')}
                value={list.filters.flatId}
                options={flats.map((f) => ({ value: f.flatId ?? '', label: f.label ?? '' }))}
                onChange={(v) => list.setFilter('flatId', v)}
              />
            </FilterBar>
          ) : undefined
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
        emptyText={t('myDues.paymentsEmpty')}
        noMatchText={t('myDues.paymentsNoMatch')}
        loadFailedText={t('myDues.paymentsLoadFailed')}
      />
    </div>
  );
}

function Figure({ label, value, testId }: { label: string; value?: string; testId: string }) {
  return (
    <div>
      <dt className="text-muted-foreground text-xs">{label}</dt>
      <dd className="text-lg font-semibold" data-testid={testId}>
        {formatInr(value ?? '0')}
      </dd>
    </div>
  );
}
