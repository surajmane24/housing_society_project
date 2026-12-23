'use client';

import { ApiError, COUNTED_FILTER, describeError, useExpenseSummary, type ExpenseSummary } from '@hsp/shared/api';
import { currentMonthIst, expenseMonths, formatInr, formatMonth } from '@hsp/shared/format';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { Button, buttonVariants } from '@/components/ui/button';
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
        <div className="flex flex-col items-start gap-3">
          <FormAlert>
            {summary.error instanceof ApiError && summary.error.isNetworkError
              ? describeError(summary.error, t)
              : t('expenses.summary.loadFailed')}
          </FormAlert>
          <Button variant="outline" onClick={() => void summary.refetch()}>
            {t('common.tryAgain')}
          </Button>
        </div>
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
            <Table data-testid="summary-categories">
              <TableHeader>
                <TableRow>
                  <TableHead className="px-1 sm:px-3">{t('expenses.fields.category')}</TableHead>
                  <TableHead className="px-1 text-right sm:px-3">{t('expenses.summary.count')}</TableHead>
                  <TableHead className="px-1 text-right sm:px-3">{t('expenses.fields.amount')}</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {rows.map((r) => {
                  const category = t(`expenses.category.${r.category}`);
                  return (
                    <TableRow key={r.category}>
                      <TableCell className="px-1 sm:px-3">
                        <Link
                          href={`/expenses?month=${month}&category=${r.category}&status=${COUNTED_FILTER}`}
                          className="font-medium underline-offset-4 hover:underline"
                          aria-label={t('expenses.summary.openCategory', { category })}
                        >
                          {category}
                        </Link>
                      </TableCell>
                      <TableCell className="px-1 text-right sm:px-3">{r.count}</TableCell>
                      <TableCell className="px-1 text-right whitespace-nowrap sm:px-3">{formatInr(r.amount)}</TableCell>
                    </TableRow>
                  );
                })}
                <TableRow className="font-semibold" data-testid="summary-total">
                  <TableCell className="px-1 sm:px-3">{t('expenses.summary.total')}</TableCell>
                  <TableCell className="px-1 text-right sm:px-3">{total.count}</TableCell>
                  <TableCell className="px-1 text-right whitespace-nowrap sm:px-3">{formatInr(total.amount)}</TableCell>
                </TableRow>
              </TableBody>
            </Table>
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
