import type { DueAllocation, OpenDue } from '@hsp/shared/api';
import { dueLabel, formatDateOnly, formatInr, isSettledInFull } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { colors } from '@/theme';

/** Which dues a payment pays and how much of each, each "(in full)" or "(₹x left)" (AC-3.2): the preview of the form and both lists of the receipt. */
export function AllocationRows({
  rows,
  testID,
  showAfter = true,
}: {
  rows: DueAllocation[];
  testID?: string;
  showAfter?: boolean;
}) {
  const { t } = useTranslation();
  return (
    <View style={styles.box} {...(testID ? { testID } : {})}>
      {rows.map((r, i) => (
        <View key={`${r.kind}-${r.billId ?? r.duesBefore ?? i}`} style={styles.row}>
          <View style={styles.text}>
            <Text style={styles.name}>
              {dueLabel(
                r,
                (date) => t('payments.account.dueBefore', { date }),
                t('payments.account.advanceLabel'),
                t('payments.account.otherLabel'),
              )}
            </Text>
          </View>
          <View style={styles.right}>
            <Text style={styles.amount}>{formatInr(r.amount ?? '0')}</Text>
            {showAfter && r.kind !== 'ADVANCE' && r.kind !== 'OTHER' ? (
              <Text style={styles.muted} testID="allocation-left">
                {`(${
                  isSettledInFull(r.outstandingAfter)
                    ? t('payments.allocation.inFull')
                    : t('payments.allocation.left', { amount: formatInr(r.outstandingAfter ?? '0') })
                })`}
              </Text>
            ) : null}
          </View>
        </View>
      ))}
    </View>
  );
}

/** The open dues of a flat, oldest first, the overdue ones marked. */
export function OpenDueRows({ dues, onOpenBill }: { dues: OpenDue[]; onOpenBill?: (billId: string) => void }) {
  const { t } = useTranslation();
  return (
    <View style={styles.box} testID="open-dues">
      {dues.map((d, i) => (
        <View key={`${d.kind}-${d.billId ?? i}`} style={styles.row}>
          <View style={styles.text}>
            <Text
              style={styles.name}
              accessibilityRole={onOpenBill && d.billId ? 'link' : 'text'}
              onPress={onOpenBill && d.billId ? () => onOpenBill(d.billId!) : undefined}
            >
              {dueLabel(d, (date) => t('payments.account.dueBefore', { date }), t('payments.account.advanceLabel'))}
            </Text>
            <Text style={d.overdue ? styles.overdue : styles.muted}>
              {d.dueDate ? formatDateOnly(d.dueDate) : ''}
              {d.overdue ? ` · ${t('payments.account.overdueTag')}` : ''}
            </Text>
          </View>
          <Text style={styles.amount}>{formatInr(d.outstanding ?? '0')}</Text>
        </View>
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 12 },
  row: { flexDirection: 'row', justifyContent: 'space-between', gap: 12 },
  text: { flexShrink: 1, minWidth: 0, gap: 2 },
  name: { fontSize: 16, fontWeight: '500', color: colors.text, flexShrink: 1 },
  muted: { color: colors.muted, fontSize: 14 },
  overdue: { color: colors.danger, fontSize: 14, fontWeight: '600' },
  right: { alignItems: 'flex-end', gap: 2 },
  amount: { fontSize: 16, fontWeight: '600', color: colors.text },
});
