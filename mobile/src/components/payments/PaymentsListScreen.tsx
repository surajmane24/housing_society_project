import { usePayments, useWings, type PaymentListItem } from '@hsp/shared/api';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { DateField } from '@/components/households/DateField';
import { ChoiceFilter, SearchFilter } from '@/components/list/Filters';
import { ListScreen } from '@/components/list/ListScreen';
import { BillingNav } from '@/components/payments/BillingNav';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

const INITIAL = { search: '', mode: '', status: '', wingId: '', receivedFrom: '', receivedTo: '' };
const DAY = /^\d{4}-\d{2}-\d{2}$/;

/** A day typed as yyyy-mm-dd: the list is asked only when the day is complete (or emptied), never with half a date. */
function DayFilter({
  testID,
  label,
  value,
  onChange,
}: {
  testID: string;
  label: string;
  value: string;
  onChange: (v: string) => void;
}) {
  const [text, setText] = useState(value);
  return (
    <DateField
      testID={testID}
      label={label}
      value={text}
      onChange={(v) => {
        setText(v);
        if (v === '' || DAY.test(v)) onChange(v);
      }}
    />
  );
}

/** S-30 on the phone: all payments with search, date received (from, to), mode, status and wing, and the live total without reversed payments (AC-6.2). */
export function PaymentsListScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const list = useListState(INITIAL, { defaultSort: 'receiptNumber,desc' });
  const payments = usePayments(client, list.query);
  const wings = useWings(client, { size: 100, sort: 'code,asc' });

  return (
    <ListScreen<PaymentListItem>
      title={t('payments.title')}
      filters={
        <>
          <BillingNav current="payments" />
          <SearchFilter
            label={t('payments.searchLabel')}
            placeholder={t('payments.searchPlaceholder')}
            value={list.filters.search}
            onChange={(v) => list.setFilter('search', v)}
          />
          <ChoiceFilter
            testID="filter-mode"
            label={t('payments.filterMode')}
            allLabel={t('common.all')}
            value={list.filters.mode}
            options={['CASH', 'UPI', 'BANK_TRANSFER', 'CHEQUE'].map((m) => ({
              value: m,
              label: t(`payments.mode.${m}`),
            }))}
            onChange={(v) => list.setFilter('mode', v)}
          />
          <ChoiceFilter
            testID="filter-status"
            label={t('payments.filterStatus')}
            allLabel={t('common.all')}
            value={list.filters.status}
            options={['RECORDED', 'REVERSED'].map((s) => ({ value: s, label: t(`payments.status.${s}`) }))}
            onChange={(v) => list.setFilter('status', v)}
          />
          <ChoiceFilter
            testID="filter-wing"
            label={t('payments.filterWing')}
            allLabel={t('common.all')}
            value={list.filters.wingId}
            options={(wings.data?.items ?? []).map((w) => ({ value: w.id, label: w.code }))}
            onChange={(v) => list.setFilter('wingId', v)}
          />
          <DayFilter
            testID="filter-from"
            label={t('payments.filterFrom')}
            value={list.filters.receivedFrom}
            onChange={(v) => list.setFilter('receivedFrom', v)}
          />
          <DayFilter
            testID="filter-to"
            label={t('payments.filterTo')}
            value={list.filters.receivedTo}
            onChange={(v) => list.setFilter('receivedTo', v)}
          />
          {payments.data ? (
            <Text style={styles.muted} testID="payments-summary">
              {t('payments.summary', {
                count: payments.data.liveCount ?? 0,
                total: formatInr(payments.data.liveTotal ?? '0'),
              })}
            </Text>
          ) : null}
        </>
      }
      renderRow={(p) => (
        <Pressable
          testID={`payment-${p.id}`}
          accessibilityRole="link"
          accessibilityLabel={t('payments.open', { number: p.receiptNumber })}
          onPress={() => router.push(`/payments/${p.id}`)}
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
          <Text style={styles.muted} testID={`payment-from-${p.id}`}>
            {[p.receivedFrom, p.reference ? `${t('payments.columns.reference')}: ${p.reference}` : '']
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
      emptyText={t('payments.empty')}
      noMatchText={t('payments.noMatch')}
      loadFailedText={t('payments.loadFailed')}
    />
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  reversed: { color: colors.danger, fontSize: 12, fontWeight: '600' },
  row: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 4 },
  rowTop: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
  name: { fontSize: 16, fontWeight: '600', color: colors.text, flexShrink: 1, minWidth: 0 },
  total: { fontSize: 16, fontWeight: '600', color: colors.text },
});
