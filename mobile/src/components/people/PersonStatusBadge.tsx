import type { PersonStatus } from '@hsp/shared/api';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { colors } from '@/theme';

/** The status of a person as a small label (the web twin is PersonStatusBadge). */
export function PersonStatusBadge({ status }: { status: PersonStatus }) {
  const { t } = useTranslation();
  return (
    <Text
      testID="person-status"
      style={[styles.badge, status === 'ACTIVE' && styles.active, status === 'DEACTIVATED' && styles.off]}
    >
      {t(`member.status.${status}`)}
    </Text>
  );
}

const styles = StyleSheet.create({
  badge: {
    alignSelf: 'flex-start',
    paddingHorizontal: 10,
    paddingVertical: 2,
    borderRadius: 10,
    overflow: 'hidden',
    backgroundColor: colors.soft,
    color: colors.text,
    fontSize: 12,
  },
  active: { backgroundColor: colors.primary, color: colors.onPrimary },
  off: { backgroundColor: colors.danger, color: colors.onPrimary },
});
