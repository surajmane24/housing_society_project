import { ApiError, describeError } from '@hsp/shared/api';
import { pageCount } from '@hsp/shared/list';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { colors } from '@/theme';

/**
 * One list screen for every list of the app, the phone twin of the web `ListPage`: title with an action, filters, sort
 * buttons, the rows, paging, and the states besides data (loading, an error with "Try again", nothing / nothing for
 * these filters). The screen decides the row and the filters; state and query come from `useListState` and a query hook.
 */
export function ListScreen<T>({
  title,
  action,
  filters,
  sortOptions,
  renderRow,
  rowKey,
  data,
  isPending,
  error,
  onRetry,
  sort,
  onSort,
  page,
  size,
  onPage,
  hasFilters,
  onClearFilters,
  emptyText,
  noMatchText,
  loadFailedText,
}: {
  title: string;
  action?: ReactNode;
  filters?: ReactNode;
  sortOptions?: { field: string; label: string }[];
  renderRow: (row: T) => ReactNode;
  rowKey: (row: T) => string;
  data: { items: T[]; totalItems: number } | undefined;
  isPending: boolean;
  error: unknown;
  onRetry: () => void;
  sort?: string | undefined;
  onSort?: (field: string) => void;
  page: number;
  size: number;
  onPage: (page: number) => void;
  hasFilters: boolean;
  onClearFilters: () => void;
  emptyText: string;
  noMatchText: string;
  loadFailedText: string;
}) {
  const { t } = useTranslation();
  const pages = data ? pageCount(data.totalItems, size) : 1;
  return (
    <AppScreen>
      <View style={styles.head}>
        <Text style={styles.title} accessibilityRole="header" testID="list-title">
          {title}
        </Text>
        {action}
      </View>
      {filters}
      {sortOptions && onSort ? (
        <View style={styles.sorts}>
          {sortOptions.map((o) => {
            const active = sort?.startsWith(`${o.field},`);
            const arrow = active ? (sort?.endsWith(',desc') ? ' ▼' : ' ▲') : '';
            return (
              <Pressable
                key={o.field}
                testID={`sort-${o.field}`}
                accessibilityRole="button"
                accessibilityLabel={t('common.sortBy', { field: o.label })}
                onPress={() => onSort(o.field)}
                style={styles.sort}
              >
                <Text style={active ? styles.sortActive : styles.sortText}>{`${o.label}${arrow}`}</Text>
              </Pressable>
            );
          })}
        </View>
      ) : null}
      {error && !data ? (
        <View style={styles.block}>
          <FormAlert>
            {error instanceof ApiError && error.isNetworkError ? describeError(error, t) : loadFailedText}
          </FormAlert>
          <Button testID="list-retry" variant="outline" label={t('common.tryAgain')} onPress={onRetry} />
        </View>
      ) : isPending ? (
        <Text style={styles.muted} accessibilityRole="progressbar">
          {t('common.loading')}
        </Text>
      ) : data && data.items.length === 0 ? (
        <View style={styles.block} testID="list-empty">
          <Text style={styles.muted}>{hasFilters ? noMatchText : emptyText}</Text>
          {hasFilters ? (
            <Button testID="list-clear" variant="outline" label={t('common.filtersCleared')} onPress={onClearFilters} />
          ) : null}
        </View>
      ) : (
        data && (
          <>
            {data.items.map((row) => (
              <View key={rowKey(row)}>{renderRow(row)}</View>
            ))}
            <Text style={styles.muted} testID="list-count">
              {t('common.items', { count: data.totalItems })}
            </Text>
            <View style={styles.pager}>
              <Button
                testID="page-previous"
                variant="outline"
                label={t('common.previous')}
                disabled={page <= 0}
                onPress={() => onPage(page - 1)}
              />
              <Text style={styles.muted}>{t('common.pageOf', { page: page + 1, pages })}</Text>
              <Button
                testID="page-next"
                variant="outline"
                label={t('common.next')}
                disabled={page + 1 >= pages}
                onPress={() => onPage(page + 1)}
              />
            </View>
          </>
        )
      )}
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  head: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 12 },
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  sorts: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  sort: { paddingVertical: 8, paddingHorizontal: 4 },
  sortText: { color: colors.muted },
  sortActive: { color: colors.text, fontWeight: '600' },
  block: { gap: 12, paddingVertical: 12 },
  muted: { color: colors.muted, fontSize: 14 },
  pager: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8 },
});
