import { useBills, useWings, type BillListItem } from '@hsp/shared/api';
import { addMonths, billLabel, currentMonthIst, formatInr, formatMonth, monthRange } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { BillPaymentText } from '@/components/billing/BillPaymentText';
import { BillStatusText } from '@/components/billing/BillStatusText';
import { ChoiceFilter, SearchFilter } from '@/components/list/Filters';
import { BillingNav } from '@/components/payments/BillingNav';
import { ListScreen } from '@/components/list/ListScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

const INITIAL = { search: '', month: '', wingId: '', kind: '', status: '', paymentStatus: '', overdue: '' };

/** S-24 on the phone: the bills of the society with search, month, kind, wing and status, and the live total (AC-12.1). */
export function BillsListScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const list = useListState(INITIAL);
  const bills = useBills(client, list.query);
  const wings = useWings(client, { size: 100, sort: 'code,asc' });
  const current = currentMonthIst();
  const months = monthRange(addMonths(current, -11), addMonths(current, 1)).reverse();

  return (
    <ListScreen<BillListItem>
      title={t('billing.bills.title')}
      filters={
        <>
          <BillingNav current="bills" />
          <SearchFilter
            label={t('billing.bills.searchLabel')}
            placeholder={t('billing.bills.searchPlaceholder')}
            value={list.filters.search}
            onChange={(v) => list.setFilter('search', v)}
          />
          <ChoiceFilter
            testID="filter-month"
            label={t('billing.bills.filterMonth')}
            allLabel={t('common.all')}
            value={list.filters.month}
            options={months.map((m) => ({ value: m, label: formatMonth(m) }))}
            onChange={(v) => list.setFilter('month', v)}
          />
          <ChoiceFilter
            testID="filter-kind"
            label={t('billing.bills.filterKind')}
            allLabel={t('common.all')}
            value={list.filters.kind}
            options={['MONTHLY', 'ONE_TIME'].map((k) => ({ value: k, label: t(`billing.kind.${k}`) }))}
            onChange={(v) => list.setFilter('kind', v)}
          />
          <ChoiceFilter
            testID="filter-wing"
            label={t('billing.bills.filterWing')}
            allLabel={t('common.all')}
            value={list.filters.wingId}
            options={(wings.data?.items ?? []).map((w) => ({ value: w.id, label: w.code }))}
            onChange={(v) => list.setFilter('wingId', v)}
          />
          <ChoiceFilter
            testID="filter-status"
            label={t('billing.bills.filterStatus')}
            allLabel={t('common.all')}
            value={list.filters.status}
            options={['ISSUED', 'CANCELLED'].map((s) => ({ value: s, label: t(`billing.status.${s}`) }))}
            onChange={(v) => list.setFilter('status', v)}
          />
          <ChoiceFilter
            testID="filter-payment"
            label={t('billing.bills.filterPayment')}
            allLabel={t('common.all')}
            value={list.filters.paymentStatus}
            options={['UNPAID', 'PARTLY_PAID', 'PAID'].map((s) => ({ value: s, label: t(`payments.billStatus.${s}`) }))}
            onChange={(v) => list.setFilter('paymentStatus', v)}
          />
          <ChoiceFilter
            testID="filter-overdue"
            label={t('dues.overdueOnly')}
            allLabel={t('common.all')}
            value={list.filters.overdue}
            options={[{ value: 'true', label: t('dues.overdueOnly') }]}
            onChange={(v) => list.setFilter('overdue', v)}
          />
          {bills.data ? (
            <Text style={styles.muted} testID="bills-summary">
              {t('billing.bills.summaryDues', {
                count: bills.data.totalItems ?? 0,
                total: formatInr(bills.data.liveTotal ?? '0'),
                outstanding: formatInr(bills.data.outstandingTotal ?? '0'),
              })}
            </Text>
          ) : null}
        </>
      }
      renderRow={(b) => (
        <Pressable
          testID={`bill-${b.id}`}
          accessibilityRole="link"
          accessibilityLabel={t('billing.bills.open', { number: b.billNumber })}
          onPress={() => router.push(`/bills/${b.id}`)}
          style={styles.row}
        >
          <View style={styles.rowTop}>
            <Text style={styles.name}>{b.flatLabel}</Text>
            <Text style={styles.total}>{formatInr(b.total ?? '0')}</Text>
          </View>
          <Text style={styles.muted}>{[billLabel(b), b.billNumber].filter(Boolean).join(' · ')}</Text>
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
      emptyText={t('billing.bills.empty')}
      noMatchText={t('billing.bills.noMatch')}
      loadFailedText={t('billing.bills.loadFailed')}
    />
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  overdue: { color: colors.danger, fontSize: 14, fontWeight: '600' },
  row: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 4 },
  rowTop: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
  name: { fontSize: 16, fontWeight: '600', color: colors.text, flexShrink: 1, minWidth: 0 },
  total: { fontSize: 16, fontWeight: '600', color: colors.text },
});
