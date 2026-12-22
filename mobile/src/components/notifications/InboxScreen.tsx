import { COMMITTEE_ROLES, useInboxItems, useMarkAllRead, useMe, type InboxItem } from '@hsp/shared/api';
import { NOTIFICATION_CATEGORIES } from '@hsp/shared/constants';
import { formatInboxTime } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { ChoiceFilter } from '@/components/list/Filters';
import { ListScreen } from '@/components/list/ListScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

const INITIAL = { unreadOnly: '', category: '' };

/** S-34 on the phone: my notifications, newest first, with the same filters and "Mark all as read" as the web (AC-4.1, 4.4, 4.5, 4.9). */
export function InboxScreen() {
  const { t } = useTranslation();
  const router = useRouter();
  const client = useHspClient();
  const me = useMe(client).data;
  const list = useListState(INITIAL);
  const items = useInboxItems(client, list.query);
  const markAll = useMarkAllRead(client);
  const committee = (me?.roles ?? []).some((r) => (COMMITTEE_ROLES as readonly string[]).includes(r));
  const categories = NOTIFICATION_CATEGORIES.filter((c) => c !== 'COMMITTEE_ALERTS' || committee);
  return (
    <ListScreen<InboxItem>
      title={t('notifications.inbox.title')}
      action={
        <Button
          testID="mark-all-read"
          variant="outline"
          label={t('notifications.inbox.markAllRead')}
          onPress={() => markAll.mutate()}
          disabled={markAll.isPending}
        />
      }
      filters={
        <View>
          <ChoiceFilter
            testID="filter-unread"
            label={t('notifications.inbox.unreadOnly')}
            allLabel={t('common.all')}
            value={list.filters.unreadOnly}
            options={[{ value: 'true', label: t('notifications.inbox.unreadOnly') }]}
            onChange={(v) => list.setFilter('unreadOnly', v)}
          />
          <ChoiceFilter
            testID="filter-category"
            label={t('notifications.inbox.category')}
            allLabel={t('common.all')}
            value={list.filters.category}
            options={categories.map((c) => ({ value: c, label: t(`notificationCategory.${c}`) }))}
            onChange={(v) => list.setFilter('category', v)}
          />
        </View>
      }
      renderRow={(i) => (
        <Pressable
          testID={`inbox-${i.id}`}
          accessibilityRole="link"
          accessibilityLabel={t('notifications.inbox.open', { title: i.title })}
          onPress={() => router.push(`/notifications/${i.id}`)}
          style={styles.row}
        >
          <View style={styles.rowTop}>
            <Text style={i.read ? styles.title : styles.unreadTitle}>{i.title}</Text>
            <Text style={styles.muted}>{formatInboxTime(i.createdAt)}</Text>
          </View>
          <Text style={styles.muted} numberOfLines={2}>
            {i.bodyStart}
          </Text>
          {!i.read ? <Text style={styles.badge}>{t('notifications.inbox.unread')}</Text> : null}
        </Pressable>
      )}
      rowKey={(i) => i.id}
      data={items.data ? { items: items.data.items, totalItems: items.data.totalItems } : undefined}
      isPending={items.isPending}
      error={items.error}
      onRetry={() => void items.refetch()}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={list.hasFilters}
      onClearFilters={list.reset}
      emptyText={t('notifications.inbox.empty')}
      noMatchText={t('notifications.inbox.noMatch')}
      loadFailedText={t('notifications.inbox.loadFailed')}
    />
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  row: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 4 },
  rowTop: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
  title: { fontSize: 16, color: colors.text, flexShrink: 1, minWidth: 0 },
  unreadTitle: { fontSize: 16, fontWeight: '700', color: colors.text, flexShrink: 1, minWidth: 0 },
  badge: { color: colors.text, fontSize: 12, fontWeight: '600' },
});
