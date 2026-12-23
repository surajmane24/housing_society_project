'use client';

import type { ChargePreview } from '@hsp/shared/api';
import { billLineBasis, formatDateOnly, formatInr } from '@hsp/shared/format';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import type { Column } from '@/components/list/DataTable';
import { DataTable } from '@/components/list/DataTable';
import { Pagination } from '@/components/list/Pagination';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';

const PAGE = 50;
type Row = NonNullable<ChargePreview['flats']>[number];

/** What a one-time charge would bill: the count, the total and a row for every flat with its basis; "Issue n bills" asks once more (AC-1.2, 2.1). */
export function ChargePreviewPanel({
  title,
  preview,
  busy,
  onBack,
  onIssue,
}: {
  title: string;
  preview: ChargePreview;
  busy: boolean;
  onBack: () => void;
  onIssue: () => void;
}) {
  const { t } = useTranslation();
  const [page, setPage] = useState(0);
  // the preview takes the place of the form: bring it into view and tell a screen reader
  const panel = useRef<HTMLDivElement>(null);
  useEffect(() => panel.current?.focus(), []);
  const flats = preview.flats ?? [];
  const facts = {
    count: preview.flatCount ?? 0,
    total: formatInr(preview.total ?? '0'),
    dueDate: preview.dueDate ? formatDateOnly(preview.dueDate) : '',
  };
  const columns: Column<Row>[] = [
    { key: 'flat', header: t('billing.preview.flat'), wrap: 'nowrap', cell: (f) => f.label },
    {
      key: 'billedTo',
      header: t('billing.preview.billedTo'),
      stackOnSmall: true,
      cell: (f) => ((f.billedTo ?? []).length > 0 ? f.billedTo?.join(', ') : t('billing.ownerNotRecorded')),
    },
    {
      key: 'basis',
      header: t('billing.bill.basis'),
      stackOnSmall: true,
      cell: (f) => billLineBasis(f, t('billing.fixed')),
    },
    {
      key: 'amount',
      header: t('billing.charges.preview.amount'),
      align: 'right',
      wrap: 'nowrap',
      cell: (f) => formatInr(f.amount ?? '0'),
    },
  ];
  return (
    <Card ref={panel} tabIndex={-1} className="outline-none" data-testid="charge-preview">
      <CardHeader>
        <CardTitle className="text-lg [overflow-wrap:anywhere]">
          {t('billing.charges.preview.title', { title })}
        </CardTitle>
        <p className="font-medium" data-testid="charge-preview-summary">
          {t('billing.charges.preview.summary', facts)}
        </p>
      </CardHeader>
      <CardContent className="flex flex-col gap-4">
        <DataTable
          columns={columns}
          rows={flats.slice(page * PAGE, (page + 1) * PAGE)}
          rowKey={(f) => f.flatId ?? ''}
        />
        <Pagination page={page} size={PAGE} totalItems={flats.length} onPage={setPage} />
        <div className="flex flex-wrap gap-3">
          <Button type="button" variant="outline" disabled={busy} onClick={onBack}>
            {t('billing.charges.preview.back')}
          </Button>
          <ConfirmDialog
            trigger={
              <Button type="button" disabled={busy}>
                {busy
                  ? t('billing.charges.preview.issuing')
                  : t('billing.charges.preview.issue', { count: facts.count })}
              </Button>
            }
            title={t('billing.charges.preview.confirmTitle')}
            description={t('billing.charges.preview.confirmText', facts)}
            confirmLabel={t('billing.charges.preview.confirm')}
            cancelLabel={t('common.cancel')}
            onConfirm={onIssue}
          />
        </div>
      </CardContent>
    </Card>
  );
}
