import { billPaymentLabel, formatInr } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { colors } from '@/theme';

/**
 * The payment status of a live bill (Unpaid, Partly paid or Paid, plus Overdue) and what is still to pay, on one line (AC-7.1). Shown in the
 * committee list and in My bills. A cancelled bill has no payment status: nothing is shown, its status line says "Cancelled".
 */
export function BillPaymentText({
  id,
  paymentStatus,
  overdue,
  outstanding,
}: {
  id?: string;
  paymentStatus?: string;
  overdue?: boolean;
  outstanding?: string;
}) {
  const { t } = useTranslation();
  if (!paymentStatus) return null;
  return (
    <Text style={overdue ? styles.overdue : styles.muted} testID={`payment-status-${id}`}>
      {billPaymentLabel(t, paymentStatus, overdue)} · {formatInr(outstanding ?? '0')}
    </Text>
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  overdue: { color: colors.danger, fontSize: 14, fontWeight: '600' },
});
