import type { ExpenseStatusName } from '@hsp/shared/validation';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { colors } from '@/theme';

/** The status of an expense in words; the ones that are in no total are muted, a rejected one is red. */
export function ExpenseStatusText({ status }: { status: ExpenseStatusName }) {
  const { t } = useTranslation();
  const counted = status === 'RECORDED' || status === 'APPROVED';
  return (
    <Text
      style={[styles.text, !counted && styles.muted, status === 'REJECTED' && styles.danger]}
      testID="expense-status"
    >
      {t(`expenses.status.${status}`)}
    </Text>
  );
}

const styles = StyleSheet.create({
  text: { color: colors.text, fontSize: 14, fontWeight: '600' },
  muted: { color: colors.muted },
  danger: { color: colors.danger },
});
