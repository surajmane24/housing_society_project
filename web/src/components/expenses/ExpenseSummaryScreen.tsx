'use client';

import { useExpenseSummary, type ExpenseSummary } from '@hsp/shared/api';
import { DASHBOARD_LINKS } from '@hsp/shared/constants';
import { currentMonthIst, expenseMonths, formatInr, formatMonth } from '@hsp/shared/format';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { CategoryTable } from '@/components/expenses/CategoryTable';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { LoadFailed } from '@/components/list/Loaded';
import { buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';

/** S-48: the counted expenses of a month by category and of its financial year by month; every figure comes from the server (F-007 US-7). */
export function ExpenseSummaryScreen() {
  const { t } = useTranslation();
  const [month, setMonth] = useState(() => currentMonthIst());
  const summary = useExpenseSummary(useHspClient(), month);
  return (
    <section className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold">{t('expenses.summary.title')}</h1>
        <Link href="/expenses" className={buttonVariants({ variant: 'outline' })}>
          {t('expenses.details.back')}
        </Link>
      </div>
      <div className="sm:max-w-xs">
        <FormField id="summary-month" label={t('expenses.list.month')}>
          {(p) => (
            <NativeSelect {...p} value={month} onChange={(e) => setMonth(e.target.value)}>
              {expenseMonths().map((m) => (
                <option key={m} value={m}>
                  {formatMonth(m)}
                </option>
              ))}
            </NativeSelect>
          )}
        </FormField>
      </div>
      {summary.data ? (
        <Figures summary={summary.data} />
      ) : summary.isPending ? (
        <p role="status" className="text-muted-foreground">
          {t('common.loading')}
        </p>
      ) : (
        <LoadFailed
          error={summary.error}
          text={t('expenses.summary.loadFailed')}
          onRetry={() => void summary.refetch()}
        />
      )}
    </section>
  );
}

function Figures({ summary }: { summary: ExpenseSummary }) {
  const { t } = useTranslation();
  const { month, rows, total, waiting, financialYear } = summary;
  return (
    <>
      <Card>
        <CardContent className="flex flex-col gap-4 pt-6">
          <h2 className="text-lg font-semibold">{formatMonth(month)}</h2>
          {rows.length === 0 ? (
            <p className="text-muted-foreground" data-testid="summary-empty">
              {t('expenses.list.empty', { month: formatMonth(month) })}
            </p>
          ) : (
            <CategoryTable
              rows={rows}
              total={total}
              hrefOf={(category) => DASHBOARD_LINKS.spentCategory.to(month, category)}
              testId="summary-categories"
              totalTestId="summary-total"
            />
          )}
          {waiting.count > 0 && (
            <p data-testid="summary-waiting">
              {t('expenses.summary.waiting', { count: waiting.count, amount: formatInr(waiting.amount) })}{' '}
              <span className="text-muted-foreground">({t('expenses.summary.notInTotal')})</span>
            </p>
          )}
        </CardContent>
      </Card>
      <Card>
        <CardContent className="flex flex-col gap-4 pt-6">
          <h2 className="text-lg font-semibold">{t('expenses.summary.year', { label: financialYear.label })}</h2>
          <Table data-testid="summary-year">
            <TableHeader>
              <TableRow>
                <TableHead className="px-1 sm:px-3">{t('expenses.list.month')}</TableHead>
                <TableHead className="px-1 text-right sm:px-3">{t('expenses.fields.amount')}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {financialYear.months.map((m) => (
                <TableRow key={m.month}>
                  <TableCell className="px-1 sm:px-3">{formatMonth(m.month)}</TableCell>
                  <TableCell className="px-1 text-right whitespace-nowrap sm:px-3">{formatInr(m.amount)}</TableCell>
                </TableRow>
              ))}
              <TableRow className="font-semibold" data-testid="summary-year-total">
                <TableCell className="px-1 sm:px-3">{t('expenses.summary.yearSoFar')}</TableCell>
                <TableCell className="px-1 text-right whitespace-nowrap sm:px-3">
                  {formatInr(financialYear.total)}
                </TableCell>
              </TableRow>
            </TableBody>
          </Table>
        </CardContent>
      </Card>
    </>
  );
}
