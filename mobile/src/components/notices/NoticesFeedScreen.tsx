import { isNotLinked, noticeFeedFacts, useMe, useNoticeFeed, type NoticeFeedItem } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { useListState } from '@hsp/shared/list';
import { useRouter } from 'expo-router';
import type { ComponentType } from 'react';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text } from 'react-native';
import { Button } from '@/components/form/Button';
import { ChoiceFilter } from '@/components/list/Filters';
import { ListScreen } from '@/components/list/ListScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';
import { NoticeCategoryFilter, NoticeSearchFilter } from './NoticeFilters';
import { NoticeMarks } from './NoticeMarks';
import { NoticeTitle } from './NoticeText';
import { NoticesNotLinked } from './NoticeUnavailable';

/** One notice in the feed (AC-8.1). */
function NoticeFeedCard({ item }: { item: NoticeFeedItem }) {
  const { t } = useTranslation();
  const router = useRouter();
  return (
    <Pressable
      testID={`notice-${item.id}`}
      accessibilityRole="link"
      onPress={() => router.push(`/notices/${item.id}`)}
      style={styles.row}
    >
      <NoticeMarks notice={item} />
      <NoticeTitle title={item.title} />
      <Text style={styles.muted}>{noticeFeedFacts(item, t)}</Text>
      <Text style={styles.text}>{item.textStart}</Text>
    </Pressable>
  );
}

/** What the feed can show, by the `type` of the item. F-011 adds its own type here (C-6); a type this app does not know is left out. */
const CARDS: Record<string, ComponentType<{ item: NoticeFeedItem }> | undefined> = { NOTICE: NoticeFeedCard };

const INITIAL = { search: '', category: '', unreadOnly: '' };

/** S-50 on the phone: the live notices for every reader, also for a manager (F-008 US-8). Writing is on the web (Q17). */
export function NoticesFeedScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const me = useMe(client).data;
  const list = useListState(INITIAL);
  const feed = useNoticeFeed(client, list.query);
  if (isNotLinked(feed.error)) return <NoticesNotLinked />;
  return (
    <ListScreen<NoticeFeedItem>
      title={t('notices.title')}
      action={
        me && hasPermission(me.permissions, 'NOTICES_MANAGE') ? (
          <Button
            testID="all-notices"
            variant="outline"
            label={t('notices.all')}
            onPress={() => router.push('/notices/all')}
          />
        ) : null
      }
      filters={
        <>
          <NoticeSearchFilter value={list.filters.search} onChange={(v) => list.setFilter('search', v)} />
          <ChoiceFilter
            testID="filter-unread"
            label={t('notices.reads.show')}
            allLabel={t('common.all')}
            value={list.filters.unreadOnly}
            options={[{ value: 'true', label: t('notices.list.unreadOnly') }]}
            onChange={(v) => list.setFilter('unreadOnly', v)}
          />
          <NoticeCategoryFilter value={list.filters.category} onChange={(v) => list.setFilter('category', v)} />
        </>
      }
      renderRow={(item) => {
        const FeedCard = CARDS[item.type]!;
        return <FeedCard item={item} />;
      }}
      rowKey={(item) => item.id}
      data={feed.data && { ...feed.data, items: feed.data.items.filter((item) => CARDS[item.type]) }}
      isPending={feed.isPending}
      error={feed.error}
      onRetry={() => void feed.refetch()}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={list.hasFilters}
      onClearFilters={list.reset}
      emptyText={t('notices.list.empty')}
      noMatchText={t('notices.list.noMatch')}
      loadFailedText={t('notices.list.loadFailed')}
    />
  );
}

const styles = StyleSheet.create({
  row: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 4 },
  muted: { color: colors.muted, fontSize: 14 },
  text: { color: colors.text, fontSize: 14 },
});
