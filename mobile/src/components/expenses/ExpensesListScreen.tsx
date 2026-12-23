import { useExpenses, type ExpenseListItem } from '@hsp/shared/api';
import { currentMonthIst, expenseMonths, formatDateOnly, formatInr, formatMonth } from '@hsp/shared/format';
import { nextSort, useListState } from '@hsp/shared/list';
import { EXPENSE_CATEGORIES, EXPENSE_LIMITS, EXPENSE_STATUSES, expenseSearch } from '@hsp/shared/validation';
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { ExpenseStatusText } from '@/components/expenses/ExpenseStatusText';
import { ChoiceFilter, SearchFilter } from '@/components/list/Filters';
import { ListScreen } from '@/components/list/ListScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** S-45 on the phone: the expenses of a month with filters, their number and the counted total (F-007 US-3). Read only: entering is on the web. */
export function ExpensesListScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const [base] = useState(() => ({ search: '', month: currentMonthIst(), category: '', status: '' }));
  const list = useListState(base, { base, defaultSort: 'expenseDate,desc' });
  const expenses = useExpenses(client, list.query);
  const { month, category, status, search } = list.filters;
  const label = (field: string) => t(`expenses.fields.${field}`);

  return (
    <ListScreen<ExpenseListItem>
      title={t('expenses.title')}
      filters={
        <>
          {expenses.data && expenses.data.waitingForMe > 0 ? (
            <Pressable
              testID="waiting-for-me"
              accessibilityRole="button"
              onPress={() => {
                list.reset();
                list.setFilter('month', '');
                list.setFilter('status', 'WAITING_APPROVAL');
              }}
              style={styles.banner}
            >
              <Text style={styles.summary}>
                {expenses.data.waitingForMe === 1
                  ? t('expenses.list.waitingForMeOne')
                  : t('expenses.list.waitingForMe', { count: expenses.data.waitingForMe })}
              </Text>
            </Pressable>
          ) : null}
          <SearchFilter
            label={t('expenses.list.search')}
            placeholder={t('expenses.list.searchPlaceholder')}
            maxLength={EXPENSE_LIMITS.searchMax * 2}
            value={search}
            onChange={(v) => list.setFilter('search', v)}
          />
          {expenseSearch(search) === null ? (
            <Text style={styles.muted} testID="search-hint">
              {t('expenses.list.searchHint')}
            </Text>
          ) : null}
          <ChoiceFilter
            testID="filter-month"
            label={t('expenses.list.month')}
            allLabel={t('expenses.list.allMonths')}
            value={month}
            options={expenseMonths()
              .slice(0, 12)
              .map((m) => ({ value: m, label: formatMonth(m) }))}
            onChange={(v) => list.setFilter('month', v)}
          />
          <ChoiceFilter
            testID="filter-status"
            label={label('status')}
            allLabel={t('common.all')}
            value={status}
            options={EXPENSE_STATUSES.map((s) => ({ value: s, label: t(`expenses.status.${s}`) }))}
            onChange={(v) => list.setFilter('status', v)}
          />
          <ChoiceFilter
            testID="filter-category"
            label={label('category')}
            allLabel={t('common.all')}
            value={category}
            options={EXPENSE_CATEGORIES.map((c) => ({ value: c, label: t(`expenses.category.${c}`) }))}
            onChange={(v) => list.setFilter('category', v)}
          />
          {expenses.data ? (
            <Text style={styles.summary} testID="expenses-summary">
              {t(expenses.data.totalItems === 1 ? 'expenses.list.foundOne' : 'expenses.list.found', {
                count: expenses.data.totalItems,
                total: formatInr(expenses.data.countedTotal),
              })}
            </Text>
          ) : null}
        </>
      }
      sortOptions={[
        { field: 'expenseDate', label: label('expenseDate') },
        { field: 'amount', label: label('amount') },
      ]}
      renderRow={(e) => (
        <Pressable
          testID={`expense-${e.id}`}
          accessibilityRole="link"
          accessibilityLabel={t('expenses.list.open', { date: formatDateOnly(e.expenseDate), vendor: e.vendor })}
          onPress={() => router.push(`/expenses/${e.id}`)}
          style={styles.row}
        >
          <View style={styles.rowTop}>
            <Text style={styles.name}>{e.vendor}</Text>
            <Text style={styles.total}>{formatInr(e.amount)}</Text>
          </View>
          <Text style={styles.muted}>
            {`${formatDateOnly(e.expenseDate)} · ${t(`expenses.category.${e.category}`)}`}
          </Text>
          {e.description ? <Text style={styles.muted}>{e.description}</Text> : null}
          <ExpenseStatusText status={e.status} />
          <Text style={styles.muted}>{`${label('files')}: ${e.fileCount}`}</Text>
        </Pressable>
      )}
      rowKey={(e) => e.id}
      data={expenses.data}
      isPending={expenses.isPending}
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

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  summary: { color: colors.text, fontSize: 14, fontWeight: '500' },
  banner: {
    minHeight: 48,
    justifyContent: 'center',
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: 8,
    backgroundColor: colors.soft,
    paddingHorizontal: 12,
  },
  row: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 4 },
  rowTop: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
  name: { fontSize: 16, fontWeight: '600', color: colors.text, flexShrink: 1, minWidth: 0 },
  total: { fontSize: 16, fontWeight: '600', color: colors.text },
});
