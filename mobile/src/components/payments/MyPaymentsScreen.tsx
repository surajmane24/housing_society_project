import { useMyPayments, type MyPaymentPage } from '@hsp/shared/api';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { ChoiceFilter } from '@/components/list/Filters';
import { ListScreen } from '@/components/list/ListScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

type Row = NonNullable<MyPaymentPage['items']>[number];
const INITIAL = { flatId: '' };

/** My payments on the phone, newest first; the flat filter shows with two or more flats (F-005 AC-15.3). */
export function MyPaymentsScreen() {
  const { t } = useTranslation();
  const router = useRouter();
  const list = useListState(INITIAL);
  const payments = useMyPayments(useHspClient(), list.query);
  const flats = payments.data?.flats ?? [];
  return (
    <ListScreen<Row>
      title={t('myDues.paymentsTitle')}
      filters={
        flats.length >= 2 ? (
          <ChoiceFilter
            testID="filter-flat"
            label={t('myDues.flatFilter')}
            allLabel={t('common.all')}
            value={list.filters.flatId}
            options={flats.map((f) => ({ value: f.flatId ?? '', label: f.label ?? '' }))}
            onChange={(v) => list.setFilter('flatId', v)}
          />
        ) : undefined
      }
      renderRow={(p) => (
        <Pressable
          testID={`payment-${p.id}`}
          accessibilityRole="link"
          accessibilityLabel={t('myDues.openPayment', { number: p.receiptNumber })}
          onPress={() => router.push(`/my-payments/${p.id}`)}
          style={styles.row}
        >
          <View style={styles.rowTop}>
            <Text style={styles.name}>{p.flatLabel}</Text>
            <Text style={styles.total}>{formatInr(p.amount ?? '0')}</Text>
          </View>
          <Text style={styles.muted}>
            {[
              p.receiptNumber,
              p.receivedOn ? formatDateOnly(p.receivedOn) : '',
              p.mode ? t(`payments.mode.${p.mode}`) : '',
            ]
              .filter(Boolean)
              .join(' · ')}
          </Text>
          <Text style={p.status === 'REVERSED' ? styles.reversed : styles.muted}>
            {p.status ? t(`payments.status.${p.status}`) : ''}
          </Text>
        </Pressable>
      )}
      rowKey={(p) => p.id ?? ''}
      data={payments.data ? { items: payments.data.items ?? [], totalItems: payments.data.totalItems ?? 0 } : undefined}
      isPending={payments.isPending}
      error={payments.error}
      onRetry={() => void payments.refetch()}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={list.hasFilters}
      onClearFilters={list.reset}
      emptyText={t('myDues.paymentsEmpty')}
      noMatchText={t('myDues.paymentsNoMatch')}
      loadFailedText={t('myDues.paymentsLoadFailed')}
    />
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  reversed: { color: colors.danger, fontSize: 12, fontWeight: '600' },
  row: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 4 },
  rowTop: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
  name: { fontSize: 16, fontWeight: '600', color: colors.text },
  total: { fontSize: 16, fontWeight: '600', color: colors.text },
});
