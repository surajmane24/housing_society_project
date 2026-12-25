import { useAllNotices, useMe, type NoticeListItem } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { NOTICE_STATES } from '@hsp/shared/constants';
import { formatDate, formatDateOnly } from '@hsp/shared/format';
import { nextSort, useListState } from '@hsp/shared/list';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text } from 'react-native';
import { ChoiceFilter } from '@/components/list/Filters';
import { ListScreen } from '@/components/list/ListScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';
import { NoticeCategoryFilter, NoticeSearchFilter } from './NoticeFilters';
import { NoticeMarks } from './NoticeMarks';
import { NoticeTitle } from './NoticeText';

const INITIAL = { search: '', status: '', category: '' };

/** S-52 on the phone: the notices of every status for the committee (F-008 US-7). Read only: writing is on the web (Q17). */
export function AllNoticesScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const me = useMe(client).data;
  const list = useListState(INITIAL, { defaultSort: 'publishedAt,desc' });
  const notices = useAllNotices(client, list.query);
  const label = (field: string) => t(`notices.fields.${field}`);
  const seesReads = Boolean(me && hasPermission(me.permissions, 'NOTICE_READS_VIEW'));

  return (
    <ListScreen<NoticeListItem>
      title={t('notices.all')}
      filters={
        <>
          <NoticeSearchFilter value={list.filters.search} onChange={(v) => list.setFilter('search', v)} />
          <ChoiceFilter
            testID="filter-status"
            label={label('status')}
            allLabel={t('common.all')}
            value={list.filters.status}
            options={NOTICE_STATES.map((s) => ({ value: s, label: t(`noticeState.${s}`) }))}
            onChange={(v) => list.setFilter('status', v)}
          />
          <NoticeCategoryFilter value={list.filters.category} onChange={(v) => list.setFilter('category', v)} />
        </>
      }
      sortOptions={[{ field: 'publishedAt', label: label('publishedAt') }]}
      renderRow={(n) => (
        <Pressable
          testID={`notice-${n.id}`}
          accessibilityRole="link"
          onPress={() => router.push(`/notices/${n.id}`)}
          style={styles.row}
        >
          <NoticeMarks notice={n} />
          <NoticeTitle title={n.title} />
          <Text style={styles.state}>{t(`noticeState.${n.state}`)}</Text>
          <Text style={styles.muted}>
            {`${t(`noticeCategory.${n.category}`)} · ${n.publishedAt ? formatDate(n.publishedAt) : t('notices.list.notPublished')}`}
          </Text>
          <Text style={styles.muted}>
            {`${label('showUntil')}: ${n.showUntil ? formatDateOnly(n.showUntil) : '–'} · ${label('files')}: ${n.files}`}
          </Text>
          {seesReads && n.read ? (
            <Text style={styles.muted}>{`${label('read')}: ${t('notices.list.readCount', { ...n.read })}`}</Text>
          ) : null}
        </Pressable>
      )}
      rowKey={(n) => n.id}
      data={notices.data}
      isPending={notices.isPending}
      error={notices.error}
      onRetry={() => void notices.refetch()}
      sort={list.sort}
      onSort={(field) => list.setSort(nextSort(list.sort, field))}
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
  state: { color: colors.text, fontSize: 14, fontWeight: '600' },
  muted: { color: colors.muted, fontSize: 14 },
});
