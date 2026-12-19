import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { colors } from '@/theme';

/** "Issued" or "Cancelled" as small text; the phone twin of the web `BillStatusBadge`. */
export function BillStatusText({ status }: { status: string | undefined }) {
  const { t } = useTranslation();
  if (!status) return null;
  return (
    <Text testID="bill-status" style={status === 'CANCELLED' ? styles.cancelled : styles.issued}>
      {t(`billing.status.${status}`)}
    </Text>
  );
}

const styles = StyleSheet.create({
  issued: { color: colors.muted, fontSize: 12, fontWeight: '600' },
  cancelled: { color: colors.danger, fontSize: 12, fontWeight: '600' },
});
