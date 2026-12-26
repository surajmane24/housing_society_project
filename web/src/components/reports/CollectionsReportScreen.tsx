'use client';

import { downloadReportFile, useCollectionsReport, type CollectionsReport } from '@hsp/shared/api';
import { formatInr, formatMonth, selectableFinancialYears } from '@hsp/shared/format';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { CategoryTable } from '@/components/expenses/CategoryTable';
import { ExportButtons } from '@/components/documents/ExportButtons';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { DataTable, type Column } from '@/components/list/DataTable';
import { SpokenAs } from '@/components/list/Figure';
import { Loaded } from '@/components/list/Loaded';
import { DuesFigures } from './DuesFigures';
import { ReportFrame } from './ReportFrame';
import { signedAmount } from './reportTexts';

/** S-60: billed, received and spent of each month of a financial year, and what is owed today (F-012 AC-4.9, 5.5, 5.6). */
export function CollectionsReportScreen() {
  const { t } = useTranslation();
  const [years] = useState(() => selectableFinancialYears());
  const [year, setYear] = useState(years[0]!);
  const client = useHspClient();
  const report = useCollectionsReport(client, year);
  return (
    <ReportFrame
      title={t('reports.collections.title')}
      chooser={
        <FormField id="report-year" label={t('reports.financialYear')}>
          {(p) => (
            <NativeSelect {...p} value={year} onChange={(e) => setYear(e.target.value)}>
              {years.map((y) => (
                <option key={y} value={y}>
                  {y}
                </option>
              ))}
            </NativeSelect>
          )}
        </FormField>
      }
      files={
        <ExportButtons
          what={{ kind: 'FINANCIAL_YEAR' as const, value: year }}
          download={(period, format) => downloadReportFile(client, 'collections-expenses', period, format)}
        />
      }
    >
      <Loaded query={report} failedText={t('reports.loadFailed')}>
        {(data) => <Report report={data} />}
      </Loaded>
    </ReportFrame>
  );
}

/** A month, or the total row, which has no month. */
type Row = CollectionsReport['total'] & { month?: string };

function Report({ report }: { report: CollectionsReport }) {
  const { t } = useTranslation();
  const { financialYear, months, total, spentByCategory, spentTotal, dues, madeAt } = report;
  const amount = (value: string | null | undefined) => (value ? formatInr(value) : '');
  // a column the person may not see is not sent by the server and has no heading here (AC-5.8)
  const columns: Column<Row>[] = [
    {
      key: 'month',
      header: t('dashboard.month'),
      cell: (r) => (r.month ? formatMonth(r.month) : t('reports.total')),
    },
    ...(total.billed ? [money('billed', t('dashboard.collections.billed'), (r) => amount(r.billed))] : []),
    money('received', t('reports.collections.received'), (r) => amount(r.received)),
    ...(total.spent ? [money('spent', t('dashboard.income.spent'), (r) => amount(r.spent))] : []),
    ...(total.receivedMinusSpent
      ? [
          {
            key: 'difference',
            header: t('dashboard.income.difference'),
            align: 'right' as const,
            wrap: 'nowrap' as const,
            wrapHeader: true,
            cell: (r: Row) => (r.receivedMinusSpent ? <SpokenAs {...signedAmount(r.receivedMinusSpent, t)} /> : ''),
          },
        ]
      : []),
  ];
  return (
    <>
      <DataTable<Row> columns={columns} rows={months} rowKey={(r) => r.month ?? 'total'} total={total} />
      <p className="text-muted-foreground text-sm">{t('dashboard.income.note')}</p>
      {spentByCategory && spentTotal && (
        <>
          <h2 className="text-lg font-semibold">{t('reports.collections.byCategory', { year: financialYear })}</h2>
          {spentByCategory.length === 0 ? (
            <p className="text-muted-foreground text-sm">{t('dashboard.income.noneSpent')}</p>
          ) : (
            <CategoryTable
              rows={spentByCategory}
              total={{ amount: spentTotal }}
              testId="year-by-category"
              totalTestId="year-spent-total"
            />
          )}
        </>
      )}
      <DuesFigures dues={dues} asOf={madeAt} />
    </>
  );
}

/** An amount: a column on a wide screen, a line with its label under the month on a phone. */
const money = (key: string, header: string, cell: (row: Row) => string): Column<Row> => ({
  key,
  header,
  align: 'right',
  wrap: 'nowrap',
  wrapHeader: true,
  stackOnSmall: true,
  stackLabel: true,
  cell,
});
