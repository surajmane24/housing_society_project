'use client';

import type { BillPreview } from '@hsp/shared/api';
import { formatDateOnly, formatInr, formatMonth } from '@hsp/shared/format';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { FormAlert } from '@/components/form/FormAlert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';

const PAGE = 50;

/** The preview of a month (AC-8.1 to 8.3): summary, per head, skipped flats, problems in red, every flat paged, and "Generate N bills". */
export function BillPreviewPanel({
  preview,
  canGenerate,
  busy,
  onGenerate,
}: {
  preview: BillPreview;
  /** False for the next month: it can be previewed, not generated (AC-9.4). */
  canGenerate: boolean;
  busy: boolean;
  onGenerate: () => void;
}) {
  const { t } = useTranslation();
  const [page, setPage] = useState(0);
  const month = formatMonth(preview.month ?? '1970-01');
  const flats = preview.flats ?? [];
  const pages = Math.max(1, Math.ceil(flats.length / PAGE));
  const problems = preview.problems ?? [];
  const toBill = preview.flatsToBill ?? 0;
  const total = formatInr(preview.grandTotal ?? '0');
  const summary = [
    { label: t('billing.preview.toBill'), value: toBill },
    { label: t('billing.preview.alreadyBilled'), value: preview.flatsAlreadyBilled ?? 0 },
    { label: t('billing.preview.skipped'), value: preview.flatsSkipped ?? 0 },
    { label: t('billing.preview.grandTotal'), value: total },
    ...((preview.lateFeeFlats ?? 0) > 0
      ? [
          {
            label: t('billing.preview.lateFeeFlats', { count: preview.lateFeeFlats }),
            value: t('billing.preview.lateFeeTotal', { amount: formatInr(preview.lateFeeTotal ?? '0') }),
          },
        ]
      : []),
  ];
  return (
    <Card data-testid="bill-preview">
      <CardHeader>
        <CardTitle className="text-lg">{t('billing.preview.title', { month })}</CardTitle>
        {preview.billDate && preview.dueDate && (
          <p className="text-muted-foreground text-sm">
            {t('billing.preview.dates', {
              billDate: formatDateOnly(preview.billDate),
              dueDate: formatDateOnly(preview.dueDate),
            })}
          </p>
        )}
      </CardHeader>
      <CardContent className="flex flex-col gap-4">
        <dl className="grid gap-3 sm:grid-cols-4">
          {summary.map((s) => (
            <div key={s.label}>
              <dt className="text-muted-foreground text-sm">{s.label}</dt>
              <dd className="text-lg font-semibold">{s.value}</dd>
            </div>
          ))}
        </dl>
        {problems.length > 0 && (
          <FormAlert>
            <p className="font-medium">{t('billing.preview.problemsTitle')}</p>
            <ul className="list-disc pl-5">
              {problems.map((p) => (
                <li key={`${p.flatId}-${p.code}`}>
                  {t(`billing.preview.problem.${p.code}`, {
                    label: p.label,
                    total: p.total,
                    defaultValue: `${p.label}: ${p.code}`,
                  })}
                </li>
              ))}
            </ul>
          </FormAlert>
        )}
        {(preview.heads ?? []).length > 0 && (
          <div>
            <h3 className="font-medium">{t('billing.preview.perHead')}</h3>
            <ul>
              {(preview.heads ?? []).map((h) => (
                <li key={h.headId} className="flex justify-between gap-3">
                  <span className="[overflow-wrap:anywhere]">
                    {t('billing.preview.headLine', { name: h.name, lines: h.lines ?? 0 })}
                  </span>
                  <span className="whitespace-nowrap">{formatInr(h.total ?? '0')}</span>
                </li>
              ))}
            </ul>
          </div>
        )}
        {(preview.skipped ?? []).length > 0 && (
          <div>
            <h3 className="font-medium">{t('billing.preview.skippedTitle')}</h3>
            <ul className="list-disc pl-5">
              {(preview.skipped ?? []).map((s) => (
                <li key={s.flatId}>
                  {s.label}: {t(`billing.skipReason.${s.reason}`, { defaultValue: s.reason })}
                </li>
              ))}
            </ul>
          </div>
        )}
        {flats.length > 0 && (
          <div className="flex flex-col gap-2">
            <h3 className="font-medium">{t('billing.preview.perFlat')}</h3>
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>{t('billing.preview.flat')}</TableHead>
                  <TableHead>{t('billing.preview.billedTo')}</TableHead>
                  <TableHead className="text-right">{t('billing.preview.total')}</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {flats.slice(page * PAGE, (page + 1) * PAGE).map((f) => (
                  <TableRow key={f.flatId}>
                    <TableCell className="whitespace-nowrap">{f.label}</TableCell>
                    <TableCell className="[overflow-wrap:anywhere]">
                      {(f.billedTo ?? []).length > 0 ? f.billedTo?.join(', ') : t('billing.ownerNotRecorded')}
                    </TableCell>
                    <TableCell className="text-right whitespace-nowrap">
                      {formatInr(f.total ?? '0')}
                      {f.lateFee && (
                        <span className="text-muted-foreground block text-xs">
                          {t('billing.bill.lateFeeLine')} {formatInr(f.lateFee)}
                        </span>
                      )}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            {pages > 1 && (
              <div className="flex items-center justify-between gap-2">
                <Button variant="outline" size="sm" disabled={page <= 0} onClick={() => setPage(page - 1)}>
                  {t('billing.preview.previous')}
                </Button>
                <span className="text-muted-foreground text-sm">{t('common.pageOf', { page: page + 1, pages })}</span>
                <Button variant="outline" size="sm" disabled={page + 1 >= pages} onClick={() => setPage(page + 1)}>
                  {t('billing.preview.next')}
                </Button>
              </div>
            )}
          </div>
        )}
        {toBill === 0 && <p className="text-muted-foreground">{t('billing.preview.nothing')}</p>}
        {!canGenerate && <p className="text-muted-foreground text-sm">{t('billing.runs.nextMonthNote')}</p>}
        <div>
          <ConfirmDialog
            trigger={
              <Button disabled={!canGenerate || toBill === 0 || problems.length > 0 || busy}>
                {t('billing.preview.generateN', { count: toBill })}
              </Button>
            }
            title={t('billing.preview.confirmTitle', { month })}
            description={t('billing.preview.confirmText', { count: toBill, total })}
            confirmLabel={t('billing.preview.confirmButton')}
            cancelLabel={t('common.cancel')}
            onConfirm={onGenerate}
          />
        </div>
      </CardContent>
    </Card>
  );
}
