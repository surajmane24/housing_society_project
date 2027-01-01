'use client';

import {
  describeBillingError,
  useBillingSettings,
  useBillPreview,
  useBillRuns,
  useGenerateBills,
  type BillRunDetails,
} from '@hsp/shared/api';
import { addMonths, currentMonthIst, formatDateTime, formatInr, formatMonth, monthRange } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { BillPreviewPanel } from '@/components/billing/BillPreviewPanel';
import { BillRunResult } from '@/components/billing/BillRunResult';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import type { Column } from '@/components/list/DataTable';
import { ListPage } from '@/components/list/ListPage';
import { Button, buttonVariants } from '@/components/ui/button';

const NO_FILTERS = {};
type RunRow = NonNullable<ReturnType<typeof useBillRuns>['data']>['items'][number];

/** S-22 and S-23: choose a month, preview it, generate its bills, and the list of earlier runs (AC-8.1, 9.1, 12.4). */
export function BillRunsScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const settings = useBillingSettings(client).data;
  const current = currentMonthIst();
  const first = settings?.firstBillingMonth ?? null;
  const months = first && first <= addMonths(current, 1) ? monthRange(first, addMonths(current, 1)) : [];
  const [picked, setPicked] = useState<string | null>(null);
  const month = picked && months.includes(picked) ? picked : months.includes(current) ? current : (months[0] ?? '');
  const [previewMonth, setPreviewMonth] = useState<string | null>(null);
  const preview = useBillPreview(client, previewMonth ?? '', previewMonth !== null);
  const generate = useGenerateBills(client);
  const [result, setResult] = useState<BillRunDetails | null>(null);
  const [failure, setFailure] = useState<unknown>(null);
  const list = useListState(NO_FILTERS, { size: 20 });
  const runs = useBillRuns(client, { page: list.page, size: list.size });

  const run = () => {
    if (previewMonth === null) return;
    setFailure(null);
    setResult(null);
    generate.mutateAsync(previewMonth).then((r) => {
      setResult(r);
      setPreviewMonth(null);
    }, setFailure);
  };

  const columns: Column<RunRow>[] = [
    {
      key: 'month',
      header: t('billing.runs.columns.month'),
      wrap: 'nowrap',
      cell: (r) => (
        <Link
          href={`/billing/runs/${r.id}`}
          className="font-medium underline-offset-4 hover:underline"
          aria-label={t('billing.runs.open', { month: r.month ? formatMonth(r.month) : '' })}
        >
          {r.month ? formatMonth(r.month) : ''}
        </Link>
      ),
    },
    {
      key: 'by',
      header: t('billing.runs.columns.by'),
      stackOnSmall: true,
      cell: (r) => (r.trigger === 'SYSTEM' ? t('billing.system') : (r.startedByName ?? '')),
    },
    {
      key: 'started',
      header: t('billing.runs.columns.started'),
      stackOnSmall: true,
      cell: (r) => (r.startedAt ? formatDateTime(r.startedAt) : ''),
    },
    { key: 'result', header: t('billing.runs.columns.result'), cell: (r) => <BillRunResult run={r} /> },
    {
      key: 'bills',
      header: t('billing.runs.columns.bills'),
      stackOnSmall: true,
      stackLabel: true, // a bare "4" said nothing on a phone (B-133)
      cell: (r) => r.billsMade ?? 0,
    },
    { key: 'skipped', header: t('billing.runs.columns.skipped'), hideOnSmall: true, cell: (r) => r.flatsSkipped ?? 0 },
    {
      key: 'total',
      header: t('billing.runs.columns.total'),
      stackOnSmall: true,
      cell: (r) => <span className="whitespace-nowrap">{formatInr(r.total ?? '0')}</span>,
    },
  ];

  return (
    <div className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t('billing.runs.title')}</h1>
      <BillingTabs />
      {settings && (
        <p className="text-muted-foreground text-sm">
          {settings.autoBilling ? t('billing.runs.autoOn', { day: settings.billDay }) : t('billing.runs.autoOff')}
        </p>
      )}
      {!settings ? (
        <p className="text-muted-foreground">{t('common.loading')}</p>
      ) : months.length === 0 ? (
        <FormAlert tone="info">{t('billing.runs.notReady')}</FormAlert>
      ) : (
        <div className="flex flex-wrap items-end gap-3">
          <FormField id="run-month" label={t('billing.runs.month')}>
            {(p) => (
              <NativeSelect
                {...p}
                value={month}
                onChange={(e) => {
                  setPicked(e.target.value);
                  setPreviewMonth(null);
                  setResult(null);
                }}
              >
                {months.map((m) => (
                  <option key={m} value={m}>
                    {formatMonth(m)}
                  </option>
                ))}
              </NativeSelect>
            )}
          </FormField>
          <Button
            variant="outline"
            disabled={month === '' || preview.isFetching}
            onClick={() => {
              setResult(null);
              setFailure(null);
              setPreviewMonth(month);
            }}
          >
            {t('billing.runs.preview')}
          </Button>
        </div>
      )}
      {failure !== null && <FormAlert>{describeBillingError(failure, t)}</FormAlert>}
      {result && (
        <FormAlert tone="info">
          {(result.billsMade ?? 0) > 0
            ? t('billing.runs.generated', { count: result.billsMade })
            : t('billing.runs.nothingNew')}{' '}
          <Link href={`/bills?month=${result.month}`} className={buttonVariants({ variant: 'link', size: 'sm' })}>
            {t('billing.runs.billsOfMonth')}
          </Link>
        </FormAlert>
      )}
      {previewMonth !== null && preview.error && !preview.data && (
        <FormAlert>{describeBillingError(preview.error, t)}</FormAlert>
      )}
      {previewMonth !== null && preview.data && (
        <BillPreviewPanel
          preview={preview.data}
          canGenerate={previewMonth <= current}
          busy={generate.isPending}
          onGenerate={run}
        />
      )}
      <ListPage
        title={t('billing.runs.list')}
        columns={columns}
        rowKey={(r) => r.id ?? ''}
        data={runs.data}
        isPending={runs.isPending}
        isFetching={runs.isFetching}
        error={runs.error}
        onRetry={() => void runs.refetch()}
        page={list.page}
        size={list.size}
        onPage={list.setPage}
        hasFilters={false}
        onClearFilters={list.reset}
        emptyText={t('billing.runs.empty')}
        noMatchText={t('billing.runs.noMatch')}
        loadFailedText={t('billing.runs.loadFailed')}
      />
    </div>
  );
}
