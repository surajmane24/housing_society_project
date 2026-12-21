import { useMyBills, type MyBillPage } from '@hsp/shared/api';
import { formatDateOnly, formatInr, formatMonth } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { BillPaymentText } from '@/components/billing/BillPaymentText';
import { BillStatusText } from '@/components/billing/BillStatusText';
import { ChoiceFilter } from '@/components/list/Filters';
import { ListScreen } from '@/components/list/ListScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

type Row = NonNullable<MyBillPage['items']>[number];
const INITIAL = { flatId: '' };

/** S-26 on the phone: the bills of my flats, newest first; the flat filter shows with two or more flats (AC-13.1, 13.6). */
export function MyBillsScreen() {
  const { t } = useTranslation();
  const router = useRouter();
  const list = useListState(INITIAL);
  const bills = useMyBills(useHspClient(), list.query);
  const flats = bills.data?.flats ?? [];
  return (
    <ListScreen<Row>
      title={t('billing.myBills.title')}
      filters={
        flats.length >= 2 ? (
          <ChoiceFilter
            testID="filter-flat"
            label={t('billing.myBills.flatFilter')}
            allLabel={t('common.all')}
            value={list.filters.flatId}
            options={flats.map((f) => ({ value: f.flatId ?? '', label: f.label ?? '' }))}
            onChange={(v) => list.setFilter('flatId', v)}
          />
        ) : undefined
      }
      renderRow={(b) => (
        <Pressable
          testID={`bill-${b.id}`}
          accessibilityRole="link"
          accessibilityLabel={t('billing.bills.open', { number: b.billNumber })}
          onPress={() => router.push(`/my-bills/${b.id}`)}
          style={styles.row}
        >
          <View style={styles.rowTop}>
            <Text style={styles.name}>{b.flatLabel}</Text>
            <Text style={styles.total}>{formatInr(b.total ?? '0')}</Text>
          </View>
          <Text style={styles.muted}>
            {[b.billingMonth ? formatMonth(b.billingMonth) : '', b.billNumber].filter(Boolean).join(' · ')}
          </Text>
          {b.dueDate ? (
            <Text style={styles.muted}>
              {t('billing.bills.columns.due')}: {formatDateOnly(b.dueDate)}
            </Text>
          ) : null}
          <BillStatusText status={b.status} />
          <BillPaymentText id={b.id} paymentStatus={b.paymentStatus} overdue={b.overdue} outstanding={b.outstanding} />
        </Pressable>
      )}
      rowKey={(b) => b.id ?? ''}
      data={bills.data ? { items: bills.data.items ?? [], totalItems: bills.data.totalItems ?? 0 } : undefined}
      isPending={bills.isPending}
      error={bills.error}
      onRetry={() => void bills.refetch()}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={list.hasFilters}
      onClearFilters={list.reset}
      emptyText={t('billing.myBills.empty')}
      noMatchText={t('billing.myBills.noMatch')}
      loadFailedText={t('billing.myBills.loadFailed')}
    />
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  row: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 4 },
  rowTop: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
  name: { fontSize: 16, fontWeight: '600', color: colors.text, flexShrink: 1, minWidth: 0 },
  total: { fontSize: 16, fontWeight: '600', color: colors.text },
});
