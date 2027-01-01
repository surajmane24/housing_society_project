'use client';

import type { StatementReadLine } from '@hsp/shared/api';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { DataTable, type Column } from '@/components/list/DataTable';
import { PlainLine } from '@/components/text/PlainText';

const money = (amount: string | null | undefined) => (amount ? formatInr(amount) : null);

/** The first rows of a file as HSP reads them (AC-2.3). A row that will not become a line says why. */
export function SampleLines({ lines, busy }: { lines: StatementReadLine[]; busy: boolean }) {
  const { t } = useTranslation();
  const problem = (l: StatementReadLine) => (l.problem ? t(`statements.problem.${l.problem}`) : null);
  const columns: Column<StatementReadLine>[] = [
    {
      key: 'date',
      header: t('statements.columns.date'),
      wrap: 'nowrap',
      cell: (l) => (
        <>
          {l.date && <span className="block">{formatDateOnly(l.date)}</span>}
          <span className="text-muted-foreground text-xs">{t('statements.upload.row', { row: l.rowNumber })}</span>
        </>
      ),
    },
    {
      key: 'text',
      header: t('statements.columns.text'),
      stackOnSmall: true,
      cell: (l) => (l.text ? <PlainLine text={l.text} /> : null),
    },
    {
      key: 'moneyOut',
      header: t('statements.columns.moneyOut'),
      align: 'right',
      wrap: 'nowrap',
      wrapHeader: true,
      stackOnSmall: true,
      stackLabel: true,
      cell: (l) => money(l.moneyOut),
    },
    {
      key: 'reference',
      header: t('statements.columns.reference'),
      stackOnSmall: true,
      stackLabel: true,
      cell: (l) => (l.reference ? <PlainLine text={l.reference} /> : null),
    },
    {
      key: 'balance',
      header: t('statements.columns.balance'),
      align: 'right',
      wrap: 'nowrap',
      stackOnSmall: true,
      stackLabel: true,
      cell: (l) => money(l.balance),
    },
    {
      key: 'moneyIn',
      header: t('statements.columns.moneyIn'),
      align: 'right',
      wrap: 'words',
      cell: (l) => (
        <>
          {l.moneyIn && <strong className="block whitespace-nowrap">{formatInr(l.moneyIn)}</strong>}
          {problem(l) && <span className="text-destructive text-xs">{problem(l)}</span>}
        </>
      ),
    },
  ];
  return <DataTable columns={columns} rows={lines} rowKey={(l) => String(l.rowNumber)} busy={busy} />;
}
