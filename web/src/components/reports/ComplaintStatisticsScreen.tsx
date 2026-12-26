'use client';

import { downloadReportFile, useComplaintStatistics, type ComplaintStatistics } from '@hsp/shared/api';
import { DASHBOARD_LINKS } from '@hsp/shared/constants';
import { formatMonth, selectableFinancialYears, selectableMonths, type Period } from '@hsp/shared/format';
import type { TFunction } from 'i18next';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { ExportButtons } from '@/components/documents/ExportButtons';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { DataTable, type Column } from '@/components/list/DataTable';
import { Loaded } from '@/components/list/Loaded';
import { ReportFrame } from './ReportFrame';
import { closedHowText } from './reportTexts';

/** One chooser for months and years, so that never both are asked for. The value of an option is `MONTH:2026-12` or `FINANCIAL_YEAR:2026-27`. */
const optionOf = ({ kind, value }: Period) => `${kind}:${value}`;
const periodOf = (option: string): Period => {
  const [kind, value] = option.split(':') as [Period['kind'], string];
  return { kind, value };
};

/** S-61: complaints by category, how they were closed and the ratings of a month or a financial year: counts only (F-012 AC-7.3, 7.4, 7.6). */
export function ComplaintStatisticsScreen() {
  const { t } = useTranslation();
  const [months] = useState(() => selectableMonths());
  const [years] = useState(() => selectableFinancialYears());
  const [period, setPeriod] = useState<Period>({ kind: 'MONTH', value: months[0]! });
  const client = useHspClient();
  const statistics = useComplaintStatistics(client, period);
  return (
    <ReportFrame
      title={t('reports.statistics.title')}
      chooser={
        <FormField id="statistics-period" label={t('reports.statistics.period')}>
          {(p) => (
            <NativeSelect {...p} value={optionOf(period)} onChange={(e) => setPeriod(periodOf(e.target.value))}>
              <optgroup label={t('reports.statistics.years')}>
                {years.map((value) => (
                  <option key={value} value={optionOf({ kind: 'FINANCIAL_YEAR', value })}>
                    {t('expenses.summary.year', { label: value })}
                  </option>
                ))}
              </optgroup>
              <optgroup label={t('reports.statistics.months')}>
                {months.map((value) => (
                  <option key={value} value={optionOf({ kind: 'MONTH', value })}>
                    {formatMonth(value)}
                  </option>
                ))}
              </optgroup>
            </NativeSelect>
          )}
        </FormField>
      }
      files={
        <ExportButtons
          what={period}
          download={(p, format) => downloadReportFile(client, 'complaint-statistics', p, format)}
        />
      }
    >
      <Loaded query={statistics} failedText={t('reports.loadFailed')}>
        {(data) => <Statistics data={data} />}
      </Loaded>
    </ReportFrame>
  );
}

/** A category, or the total row, which has none. */
type Row = ComplaintStatistics['total'] & { category?: string };

function Statistics({ data }: { data: ComplaintStatistics }) {
  const { t } = useTranslation();
  const { period, categories, total, closed, ratings } = data;
  const columns: Column<Row>[] = [
    {
      key: 'category',
      header: t('reports.statistics.category'),
      cell: (r) => (r.category ? t(`complaintCategory.${r.category}`) : t('reports.total')),
    },
    {
      key: 'raised',
      header: t('reports.statistics.raised'),
      align: 'right',
      wrapHeader: true,
      cell: (r) =>
        r.category ? (
          <Link
            href={DASHBOARD_LINKS.raisedInCategory.to(r.category, period)}
            className="font-medium underline decoration-1 underline-offset-4 hover:decoration-2"
            aria-label={`${t(`complaintCategory.${r.category}`)}, ${r.raised}, ${t('dashboard.open.complaints')}`}
          >
            {r.raised}
            <span aria-hidden="true"> ›</span>
          </Link>
        ) : (
          r.raised
        ),
    },
    {
      key: 'notClosed',
      header: t('reports.statistics.notClosed'),
      align: 'right',
      wrapHeader: true,
      cell: (r) => r.notClosed,
    },
  ];
  return (
    <>
      <DataTable<Row> columns={columns} rows={categories} rowKey={(r) => r.category ?? 'total'} total={total} />
      <p data-testid="statistics-closed">
        <strong className="font-semibold">{`${t('reports.statistics.closed')}: ${closed.total}`}</strong>
        {` (${closedHowText(closed, t)})`}
      </p>
      <p data-testid="statistics-ratings">{ratingsText(ratings, t)}</p>
    </>
  );
}

/** "Ratings given in the period: 4.2 (38 ratings)" or "No ratings in this period"; the server rounds the average (AC-7.4). */
function ratingsText({ average, count }: ComplaintStatistics['ratings'], t: TFunction): string {
  if (count === 0 || typeof average !== 'number') return t('reports.statistics.noRatings');
  return t(count === 1 ? 'reports.statistics.ratingsOne' : 'reports.statistics.ratings', {
    average: average.toFixed(1),
    ratings: count,
  });
}
