'use client';

import { ApiError, describeError, useBillRun } from '@hsp/shared/api';
import { formatDateTime, formatInr, formatMonth } from '@hsp/shared/format';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { BillRunResult } from '@/components/billing/BillRunResult';
import { FormAlert } from '@/components/form/FormAlert';
import { DetailsList } from '@/components/list/DetailsList';
import { buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/** S-23: one bill run with its numbers and the flats that got no bill (AC-12.4). */
export function BillRunScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const run = useBillRun(useHspClient(), id);
  if (run.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  const r = run.data;
  if (!r) {
    return (
      <FormAlert>
        {run.error instanceof ApiError && run.error.status === 404
          ? t('billing.runs.notFound')
          : describeError(run.error, t)}
      </FormAlert>
    );
  }
  const month = r.month ? formatMonth(r.month) : '';
  const rows = [
    {
      key: 'result',
      label: t('billing.runs.columns.result'),
      value: <BillRunResult run={{ ...r, failureFlatLabel: r.failureFlatLabel }} />,
    },
    {
      key: 'by',
      label: t('billing.runs.columns.by'),
      value: r.trigger === 'SYSTEM' ? t('billing.system') : (r.startedByName ?? ''),
    },
    { key: 'started', label: t('billing.runs.startedAt'), value: r.startedAt ? formatDateTime(r.startedAt) : '' },
    { key: 'finished', label: t('billing.runs.finishedAt'), value: r.finishedAt ? formatDateTime(r.finishedAt) : '' },
    { key: 'bills', label: t('billing.runs.columns.bills'), value: r.billsMade ?? 0 },
    { key: 'already', label: t('billing.runs.alreadyBilled'), value: r.flatsAlreadyBilled ?? 0 },
    { key: 'skipped', label: t('billing.runs.columns.skipped'), value: r.flatsSkipped ?? 0 },
    { key: 'total', label: t('billing.runs.columns.total'), value: formatInr(r.total ?? '0') },
  ];
  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t('billing.runs.detailsTitle', { month })}</h1>
      <BillingTabs />
      <Card>
        <CardContent className="pt-6">
          <DetailsList rows={rows} />
        </CardContent>
      </Card>
      {(r.skipped ?? []).length > 0 && (
        <div>
          <h2 className="font-medium">{t('billing.runs.skippedTitle')}</h2>
          <ul className="list-disc pl-5">
            {(r.skipped ?? []).map((s) => (
              <li key={s.flatId}>
                {s.label}: {t(`billing.skipReason.${s.reason}`, { defaultValue: s.reason })}
              </li>
            ))}
          </ul>
        </div>
      )}
      <div className="flex flex-wrap gap-3">
        <Link href={`/bills?month=${r.month}`} className={buttonVariants()}>
          {t('billing.runs.billsOfMonth')}
        </Link>
        <Link href="/billing/runs" className={buttonVariants({ variant: 'outline' })}>
          {t('billing.runs.back')}
        </Link>
      </div>
    </section>
  );
}
