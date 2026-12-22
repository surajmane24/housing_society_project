import { ApiError, describeError, useInboxItem, useMarkRead } from '@hsp/shared/api';
import { formatDateTime, notificationTarget } from '@hsp/shared/format';
import { useRouter, type Href } from 'expo-router';
import { useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** S-35 on the phone: one notification; opening marks it read once (AC-4.3); "Open" only while the Source is available (AC-4.6). */
export function InboxItemScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const router = useRouter();
  const client = useHspClient();
  const query = useInboxItem(client, id);
  const markRead = useMarkRead(client);
  const marked = useRef(false);
  const item = query.data;
  useEffect(() => {
    if (item && !item.read && !marked.current) {
      marked.current = true;
      markRead.mutate(item.id);
    }
  }, [item, markRead]);

  if (query.isPending) {
    return (
      <AppScreen>
        <Text style={styles.muted}>{t('common.loading')}</Text>
      </AppScreen>
    );
  }
  if (!item) {
    return (
      <AppScreen>
        <FormAlert>
          {query.error instanceof ApiError && query.error.status === 404
            ? t('notifications.item.loadFailed')
            : describeError(query.error, t)}
        </FormAlert>
      </AppScreen>
    );
  }
  const target = notificationTarget(item.source);
  return (
    <AppScreen>
      <Text style={styles.title}>{item.title}</Text>
      <Text style={styles.muted}>
        {formatDateTime(item.createdAt)}
        {item.flatLabel ? ` · ${item.flatLabel}` : ''}
      </Text>
      <View style={styles.card}>
        <Text style={styles.body} testID="inbox-item-body">
          {item.body}
        </Text>
      </View>
      {target ? (
        <Button testID="inbox-open" label={t('notifications.item.open')} onPress={() => router.push(target as Href)} />
      ) : null}
      {item.source && !target ? <Text style={styles.muted}>{t('notifications.item.notAvailable')}</Text> : null}
      <Button variant="link" label={t('notifications.item.back')} onPress={() => router.push('/notifications')} />
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 22, fontWeight: '600', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 16 },
  body: { fontSize: 16, color: colors.text, lineHeight: 22 },
});
