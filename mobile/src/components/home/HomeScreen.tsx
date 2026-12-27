import { useMe, useUnreadCount } from '@hsp/shared/api';
import { hasPermission, visibleMenu } from '@hsp/shared/auth';
import { formatUnreadCount } from '@hsp/shared/format';
import { useRouter, type Href } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { NoEmailNotice } from '@/components/home/NoEmailNotice';
import { AppScreen } from '@/components/layout/AppScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** S-4: name, society, roles and the menu of what this person may use (AC-1.2, 3.2, 4.5). */
export function HomeScreen() {
  const { t } = useTranslation();
  const router = useRouter();
  const client = useHspClient();
  const me = useMe(client).data;
  // AC-4.2: the number of unread notifications next to the menu entry; asked again every minute
  const allowed = Boolean(me && hasPermission(me.permissions, 'NOTIFICATIONS_OWN'));
  const unread = formatUnreadCount(useUnreadCount(client, allowed).data);
  if (!me) return null;
  const items = visibleMenu(me.permissions, { platform: 'mobile', hasFlat: me.flatLabels.length > 0 }).filter(
    (i) => i.path !== '/',
  );
  return (
    <AppScreen>
      <Text style={styles.title} testID="greeting">
        {t('home.greeting', { name: me.name })}
      </Text>
      <NoEmailNotice me={me} />
      <View style={styles.card}>
        <Text style={styles.muted}>{t('home.society')}</Text>
        <Text style={styles.value} testID="home-society">
          {me.society.name}
        </Text>
        <Text style={styles.muted}>{t('home.roles')}</Text>
        <Text style={styles.value} testID="home-roles">
          {me.roles.map((r) => t(`roles.${r}`)).join(', ')}
        </Text>
      </View>
      <Text style={styles.section}>{t('home.menu')}</Text>
      {items.map((item) => (
        <Pressable
          key={item.path}
          testID={`menu-${item.path.slice(1)}`}
          accessibilityRole="button"
          accessibilityLabel={t(item.labelKey)}
          onPress={() => router.push(item.path as Href)}
          style={styles.item}
        >
          <Text style={styles.itemText}>
            {t(item.labelKey)}
            {item.path === '/notifications' && unread ? (
              <Text testID="unread-count" style={styles.count}>{`  ${unread}`}</Text>
            ) : null}
          </Text>
        </Pressable>
      ))}
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 16, gap: 4 },
  muted: { color: colors.muted, fontSize: 14 },
  value: { fontSize: 16, fontWeight: '500', color: colors.text, marginBottom: 8 },
  section: { fontSize: 16, fontWeight: '600', color: colors.text, marginTop: 8 },
  item: { borderWidth: 1, borderColor: colors.border, borderRadius: 8, padding: 16, minHeight: 48 },
  itemText: { fontSize: 16, fontWeight: '500', color: colors.text },
  count: { fontSize: 16, fontWeight: '700', color: colors.text },
});
