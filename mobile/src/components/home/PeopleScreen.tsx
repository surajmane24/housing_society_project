import { hasPermission } from '@hsp/shared/auth';
import { useMe } from '@hsp/shared/api';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { AppScreen } from '@/components/layout/AppScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/**
 * S-5 comes in slice B (T-18). Until then this screen only shows that the permission check works: somebody without
 * PEOPLE_VIEW sees "You do not have access" (AC-3.2).
 */
export function PeopleScreen() {
  const { t } = useTranslation();
  const me = useMe(useHspClient()).data;
  if (!me) return null;
  const allowed = hasPermission(me.permissions, 'PEOPLE_VIEW');
  return (
    <AppScreen>
      <Text style={styles.title} testID={allowed ? 'people-title' : 'forbidden'}>
        {allowed ? t('people.title') : t('forbidden.title')}
      </Text>
      <Text style={styles.muted}>{allowed ? t('people.comingSoon') : t('forbidden.text')}</Text>
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  muted: { color: colors.muted },
});
