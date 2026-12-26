'use client';

import { COUNTED_FILTER, downloadExpensesExport, useExpenses, useMe, type ExpenseListItem } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import {
  currentMonthIst,
  expenseMonths,
  expenseYears,
  formatDateOnly,
  formatInr,
  formatMonth,
} from '@hsp/shared/format';
import { nextSort, useListState } from '@hsp/shared/list';
import { EXPENSE_CATEGORIES, EXPENSE_LIMITS, EXPENSE_STATUSES, expenseSearch } from '@hsp/shared/validation';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { ExpenseStatusBadge } from '@/components/expenses/ExpenseStatusBadge';
import { ExportButtons } from '@/components/documents/ExportButtons';
import type { Column } from '@/components/list/DataTable';
import { FilterBar, SearchFilter, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { buttonVariants } from '@/components/ui/button';

const SORT = 'expenseDate,desc';

/**
 * S-45: what waits for my approval (AC-6.8), then the expenses of a month with filters, their number and the counted total
 * (F-007 AC-3.1 to 3.3, 3.5). It opens with the current month; a link (a row of the summary, AC-7.4) names the filters it wants, `month: ''` being all months.
 */
export function ExpensesListScreen({ initial }: { initial?: { month?: string; category?: string; status?: string } }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const [base] = useState(() => ({
    search: '',
    month: currentMonthIst(),
    financialYear: '',
    category: '',
    status: '',
  }));
  const [first] = useState(() => ({ ...base, ...initial }));
  const list = useListState(first, { base, defaultSort: SORT });
  const expenses = useExpenses(client, list.query);
  const canManage = Boolean(me && hasPermission(me.permissions, 'EXPENSES_MANAGE'));
  const { month, financialYear, category, status, search } = list.filters;
  /** One of the two at a time (F-012 AC-10.3). */
  const setPeriod = (name: 'month' | 'financialYear', value: string) => {
    list.setFilter(name === 'month' ? 'financialYear' : 'month', '');
    list.setFilter(name, value);
  };
  const label = (field: string) => t(`expenses.fields.${field}`);

  const columns: Column<ExpenseListItem>[] = [
    {
      key: 'date',
      header: label('expenseDate'),
      sortField: 'expenseDate',
      cell: (e) => (
        <Link
          href={`/expenses/${e.id}`}
          className="font-medium whitespace-nowrap underline-offset-4 hover:underline"
          aria-label={t('expenses.list.open', { date: formatDateOnly(e.expenseDate), vendor: e.vendor })}
        >
          {formatDateOnly(e.expenseDate)}
        </Link>
      ),
    },
    {
      key: 'category',
      header: label('category'),
      stackOnSmall: true,
      // the words of a category stay whole; the column is as wide as the longest one
      cell: (e) => <span className="[overflow-wrap:normal]">{t(`expenses.category.${e.category}`)}</span>,
    },
    { key: 'vendor', header: label('vendor'), stackOnSmall: true, cell: (e) => e.vendor },
    { key: 'description', header: label('description'), stackOnSmall: true, cell: (e) => e.description ?? '' },
    {
      key: 'amount',
      header: label('amount'),
      sortField: 'amount',
      wrap: 'nowrap',
      align: 'right',
      cell: (e) => formatInr(e.amount),
    },
    {
      key: 'status',
      header: label('status'),
      stackOnSmall: true,
      cell: (e) => <ExpenseStatusBadge status={e.status} />,
    },
    {
      key: 'files',
      header: label('files'),
      stackOnSmall: true,
      stackLabel: true,
      align: 'right',
      cell: (e) => e.fileCount,
    },
  ];

  return (
    <ListPage
      title={t('expenses.title')}
      action={
        <div className="flex flex-wrap gap-3">
          <Link href="/expenses/summary" className={buttonVariants({ variant: 'outline' })}>
            {t('expenses.summary.open')}
          </Link>
          <Link href="/expenses/settings" className={buttonVariants({ variant: 'outline' })}>
            {t('expenses.settings.open')}
          </Link>
          {canManage && (
            <Link href="/expenses/new" className={buttonVariants()}>
              {t('expenses.new')}
            </Link>
          )}
          <ExportButtons
            excelOnly
            excelLabel={t('export.list')}
            what={{ ...list.filters, sort: list.sort }}
            download={(filters) => downloadExpensesExport(client, filters)}
          />
        </div>
      }
      filters={
        <>
          {expenses.data && expenses.data.waitingForMe > 0 && (
            <Link
              href="/expenses?month=all&status=WAITING_APPROVAL"
              // the address may be open already, with filters changed by hand since
              onClick={() => {
                list.reset();
                list.setFilter('month', '');
                list.setFilter('status', 'WAITING_APPROVAL');
              }}
              className="bg-secondary text-secondary-foreground self-start rounded-md border px-3 py-2 text-sm font-medium underline-offset-4 hover:underline"
              data-testid="waiting-for-me"
            >
              {expenses.data.waitingForMe === 1
                ? t('expenses.list.waitingForMeOne')
                : t('expenses.list.waitingForMe', { count: expenses.data.waitingForMe })}
            </Link>
          )}
          <FilterBar>
            <div>
              <SearchFilter
                id="expenses-search"
                label={t('expenses.list.search')}
                placeholder={t('expenses.list.searchPlaceholder')}
                // the server counts characters; an emoji is two units of `maxLength`
                maxLength={EXPENSE_LIMITS.searchMax * 2}
                value={search}
                onChange={(v) => list.setFilter('search', v)}
              />
              {expenseSearch(search) === null && (
                <p role="status" className="text-muted-foreground mt-1.5 text-sm">
                  {t('expenses.list.searchHint')}
                </p>
              )}
            </div>
            <SelectFilter
              id="expenses-month"
              label={t('expenses.list.month')}
              value={month}
              allLabel={t('expenses.list.allMonths')}
              options={expenseMonths(first.month).map((m) => ({ value: m, label: formatMonth(m) }))}
              onChange={(v) => setPeriod('month', v)}
            />
            <SelectFilter
              id="expenses-year"
              label={t('expenses.list.year')}
              value={financialYear}
              allLabel={t('expenses.list.allYears')}
              options={expenseYears().map((y) => ({ value: y, label: y }))}
              onChange={(v) => setPeriod('financialYear', v)}
            />
            <SelectFilter
              id="expenses-category"
              label={label('category')}
              value={category}
              options={EXPENSE_CATEGORIES.map((c) => ({ value: c, label: t(`expenses.category.${c}`) }))}
              onChange={(v) => list.setFilter('category', v)}
            />
            <SelectFilter
              id="expenses-status"
              label={label('status')}
              value={status}
              options={[...EXPENSE_STATUSES, COUNTED_FILTER].map((s) => ({
                value: s,
                label: t(`expenses.status.${s}`),
              }))}
              onChange={(v) => list.setFilter('status', v)}
            />
          </FilterBar>
          {expenses.data && (
            <p className="text-sm font-medium" data-testid="expenses-summary">
              {t(expenses.data.totalItems === 1 ? 'expenses.list.foundOne' : 'expenses.list.found', {
                count: expenses.data.totalItems,
                total: formatInr(expenses.data.countedTotal),
              })}
            </p>
          )}
        </>
      }
      columns={columns}
      rowKey={(e) => e.id}
      data={expenses.data}
      isPending={expenses.isPending}
      isFetching={expenses.isFetching}
      error={expenses.error}
      onRetry={() => void expenses.refetch()}
      sort={list.sort}
      onSort={(field) => list.setSort(nextSort(list.sort, field))}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={list.hasFilters}
      onClearFilters={list.reset}
      emptyText={t('expenses.list.empty', { month: formatMonth(base.month) })}
      noMatchText={
        month !== '' && category === '' && status === '' && search.trim() === ''
          ? t('expenses.list.empty', { month: formatMonth(month) })
          : t('expenses.list.noMatch')
      }
      loadFailedText={t('expenses.list.loadFailed')}
    />
  );
}
