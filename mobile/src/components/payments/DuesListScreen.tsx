import { useDues, useWings, type DuesListItem } from '@hsp/shared/api';
import { DUES_BANDS } from '@hsp/shared/constants';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import { nextSort, useListState } from '@hsp/shared/list';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { ChoiceFilter, SearchFilter } from '@/components/list/Filters';
import { ListScreen } from '@/components/list/ListScreen';
import { BillingNav } from '@/components/payments/BillingNav';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

const NO_FILTER = { search: '', view: '', wingId: '', overdueOnly: '', band: '' };

/** S-27 on the phone: pending dues of every flat with view, wing, overdue and band filters (F-005 US-6), sortable by flat, total dues, overdue amount and days overdue, highest dues first to begin with (AC-9.1). `initial`: the filters of a link, e.g. from "Overdue" on the dashboard (F-012 AC-12.2). */
export function DuesListScreen({ initial }: { initial?: Partial<Record<'view' | 'overdueOnly' | 'band', string>> }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const list = useListState({ ...NO_FILTER, ...initial }, { base: NO_FILTER, defaultSort: 'totalDues,desc' });
  const dues = useDues(client, list.query);
  const wings = useWings(client, { size: 100, sort: 'code,asc' });
  const advanceView = list.filters.view === 'ADVANCE';
  // as on the web (F-012 AC-6.4, B-087): the overdue dues are the defaulters list, and the screen says so
  const defaulters = !advanceView && (list.filters.overdueOnly === 'true' || list.filters.band !== '');

  return (
    <ListScreen<DuesListItem>
      title={t(defaulters ? 'dues.overdueTitle' : 'dues.title')}
      filters={
        <>
          <BillingNav current="dues" />
          {defaulters ? (
            <Text style={styles.muted} testID="dues-overdue-note">
              {t('dues.overdueNote')}
            </Text>
          ) : null}
          <SearchFilter
            label={t('dues.searchLabel')}
            placeholder={t('dues.searchPlaceholder')}
            value={list.filters.search}
            onChange={(v) => list.setFilter('search', v)}
          />
          <ChoiceFilter
            testID="filter-view"
            label={t('dues.filterView')}
            allLabel={t('common.all')}
            value={list.filters.view}
            options={['DUES', 'ADVANCE'].map((v) => ({ value: v, label: t(`dues.views.${v}`) }))}
            onChange={(v) => list.setFilter('view', v)}
          />
          <ChoiceFilter
            testID="filter-wing"
            label={t('dues.filterWing')}
            allLabel={t('common.all')}
            value={list.filters.wingId}
            options={(wings.data?.items ?? []).map((w) => ({ value: w.id, label: w.code }))}
            onChange={(v) => list.setFilter('wingId', v)}
          />
          <ChoiceFilter
            testID="filter-overdue"
            label={t('dues.overdueOnly')}
            allLabel={t('common.all')}
            value={list.filters.overdueOnly}
            options={[{ value: 'true', label: t('dues.overdueOnly') }]}
            onChange={(v) => list.setFilter('overdueOnly', v)}
          />
          <ChoiceFilter
            testID="filter-band"
            label={t('dues.filterBand')}
            allLabel={t('common.all')}
            value={list.filters.band}
            options={DUES_BANDS.map((b) => ({ value: b, label: t(`dues.bands.${b}`) }))}
            onChange={(v) => list.setFilter('band', v)}
          />
          {dues.data ? (
            <Text style={styles.muted} testID="dues-summary">
              {t('dues.summary', {
                count: dues.data.totalItems ?? 0,
                dues: formatInr(dues.data.totalDues ?? '0'),
                overdue: formatInr(dues.data.totalOverdue ?? '0'),
                advance: formatInr(dues.data.totalAdvance ?? '0'),
              })}
            </Text>
          ) : null}
        </>
      }
      sortOptions={[
        { field: 'flatLabel', label: t('dues.columns.flat') },
        { field: 'totalDues', label: t('dues.columns.total') },
        { field: 'overdueAmount', label: t('dues.columns.overdue') },
        { field: 'daysOverdue', label: t('dues.columns.days') },
      ]}
      sort={list.sort}
      onSort={(field) => list.setSort(nextSort(list.sort, field))}
      renderRow={(d) => (
        <Pressable
          testID={`due-${d.flatId}`}
          accessibilityRole="link"
          accessibilityLabel={t('dues.open', { flat: d.flatLabel })}
          onPress={() => router.push(`/dues/${d.flatId}`)}
          style={styles.row}
        >
          <View style={styles.rowTop}>
            <Text style={styles.name}>{d.flatLabel}</Text>
            <Text style={styles.total}>{formatInr(advanceView ? (d.advance ?? '0') : (d.totalDues ?? '0'))}</Text>
          </View>
          {d.primaryOwnerName ? <Text style={styles.muted}>{d.primaryOwnerName}</Text> : null}
          {!advanceView ? (
            <Text style={styles.muted} testID={`due-parts-${d.flatId}`}>
              {t('dues.columns.openingDues')} {formatInr(d.openingDues ?? '0')} · {t('dues.columns.billsOutstanding')}{' '}
              {formatInr(d.billsOutstanding ?? '0')}
            </Text>
          ) : null}
          {!advanceView && (d.daysOverdue ?? 0) > 0 ? (
            <Text style={styles.overdue}>
              {t('dues.columns.overdue')} {formatInr(d.overdueAmount ?? '0')} · {d.daysOverdue} {t('dues.columns.days')}
              {d.oldestDueDate ? ` · ${formatDateOnly(d.oldestDueDate)}` : ''}
            </Text>
          ) : null}
        </Pressable>
      )}
      rowKey={(d) => d.flatId ?? ''}
      data={dues.data ? { items: dues.data.items ?? [], totalItems: dues.data.totalItems ?? 0 } : undefined}
      isPending={dues.isPending}
      error={dues.error}
      onRetry={() => void dues.refetch()}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={list.hasFilters}
      onClearFilters={list.reset}
      emptyText={t('dues.empty')}
      noMatchText={t('dues.noMatch')}
      loadFailedText={t('dues.loadFailed')}
    />
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  overdue: { color: colors.danger, fontSize: 13 },
  row: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 4 },
  rowTop: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
  name: { fontSize: 16, fontWeight: '600', color: colors.text, flexShrink: 1, minWidth: 0 },
  total: { fontSize: 16, fontWeight: '600', color: colors.text },
});
