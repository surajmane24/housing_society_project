import { useMe } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { AppScreen } from '@/components/layout/AppScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** A screen for people with one permission; anybody else who gets there sees "You do not have access" (AC-3.2). */
export function RequirePermission({
  permission,
  children,
}: {
  /** One, or several of which one is enough. */
  permission: string | string[];
  children: ReactNode;
}) {
  const { t } = useTranslation();
  const me = useMe(useHspClient()).data;
  if (!me) return null;
  if ([permission].flat().some((p) => hasPermission(me.permissions, p))) return <>{children}</>;
  return (
    <AppScreen>
      <Text style={styles.title} testID="forbidden">
        {t('forbidden.title')}
      </Text>
      <Text style={styles.muted}>{t('forbidden.text')}</Text>
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
});
