import type { BillDetails } from '@hsp/shared/api';
import { formatDateOnly, formatDateTime, formatInr } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { colors } from '@/theme';

/** The rule in words, how the late fee was worked out, and the waiver if any (F-005 AC-11.x, 12.1). Amounts come from the server. */
export function LateFeeDetails({ bill }: { bill: BillDetails }) {
  const { t } = useTranslation();
  const rule = bill.lateFeeRule;
  const items = bill.lateFeeItems ?? [];
  const earlier = bill.earlierDuesAmount;
  const waiver = bill.lateFeeWaiver;
  if ((!rule || rule.method === 'OFF') && items.length === 0 && !earlier && !waiver) return null;
  return (
    <View style={styles.box} testID="late-fee-details">
      {rule && rule.method && rule.method !== 'OFF' ? (
        <Text style={styles.muted} testID="late-fee-rule">
          {t(`billing.bill.lateFeeRule.${rule.method}`, {
            rate: rule.rate ?? '',
            amount: formatInr(rule.amount ?? '0'),
            grace: rule.graceDays ?? 0,
          })}
        </Text>
      ) : null}
      {items.length > 0 || earlier ? <Text style={styles.title}>{t('billing.bill.lateFeeHow')}</Text> : null}
      {items.map((i) => (
        <View key={i.billNumber} style={styles.line} testID={`late-fee-item-${i.billNumber}`}>
          <Text style={styles.text}>
            {i.billNumber}
            {rule?.method === 'FIXED_AMOUNT' ? '' : ` · ${i.days} ${t('billing.bill.lateFeeDays')}`}
            {i.countedTo ? ` · ${formatDateOnly(i.countedTo)}` : ''}
          </Text>
          <Text style={styles.amount}>{formatInr(i.amount ?? '0')}</Text>
        </View>
      ))}
      {/* the late bills this person may not see are one sum, without number, days or date (B-052) */}
      {earlier ? (
        <View style={styles.line} testID="late-fee-earlier">
          <Text style={styles.text}>{t('billing.bill.lateFeeEarlier')}</Text>
          <Text style={styles.amount}>{formatInr(earlier)}</Text>
        </View>
      ) : null}
      {waiver ? (
        <View testID="late-fee-waiver">
          <Text style={styles.title}>{t('billing.bill.waived', { amount: formatInr(waiver.amount ?? '0') })}</Text>
          <Text style={styles.muted}>
            {t('billing.bill.waivedBy', {
              name: waiver.waivedByName ?? '',
              date: waiver.waivedAt ? formatDateTime(waiver.waivedAt) : '',
              reason: waiver.reason ?? '',
            })}
          </Text>
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { gap: 6 },
  muted: { color: colors.muted, fontSize: 14 },
  title: { fontSize: 16, fontWeight: '600', color: colors.text },
  line: { flexDirection: 'row', justifyContent: 'space-between', gap: 12 },
  text: { fontSize: 14, color: colors.text, flexShrink: 1, minWidth: 0 },
  amount: { fontSize: 14, fontWeight: '600', color: colors.text },
});
