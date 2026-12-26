import { isComplaintsNotLinked, useMyComplaints, type ResidentComplaintItem } from '@hsp/shared/api';
import { formatDate } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { Button } from '@/components/form/Button';
import { ChoiceFilter } from '@/components/list/Filters';
import { ListScreen } from '@/components/list/ListScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';
import { ComplaintRow, ComplaintSearchFilter } from './ComplaintListParts';
import { ComplaintsNotLinked } from './ComplaintParts';

/** `''` is "All"; the list opens with what is not closed (AC-4.2). */
const START = { search: '', show: 'NOT_CLOSED' };

/** S-55 on the phone: the complaints the person raised and may see now (US-4), from the address of the raiser only. */
export function MyComplaintsScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const list = useListState(START);
  const { search, show } = list.filters;
  const mine = useMyComplaints(client, { ...list.query, show: show || 'ALL' });
  // "You have not raised a complaint yet" must not be said to a person whose complaints are all closed
  const nothingOpen = mine.data?.items.length === 0 && show === 'NOT_CLOSED' && search.trim() === '';
  const any = useMyComplaints(client, { show: 'ALL', size: 1 }, nothingOpen);
  if (isComplaintsNotLinked(mine.error)) return <ComplaintsNotLinked />;
  return (
    <ListScreen<ResidentComplaintItem>
      title={t('complaints.title')}
      filters={
        <>
          <Button testID="raise" label={t('complaints.raise')} onPress={() => router.push('/my-complaints/new')} />
          <ComplaintSearchFilter
            placeholder={t('complaints.list.searchPlaceholder')}
            value={search}
            onChange={(v) => list.setFilter('search', v)}
          />
          <ChoiceFilter
            testID="filter-show"
            label={t('complaints.list.show')}
            allLabel={t('complaints.shown.ALL')}
            value={show}
            options={(['NOT_CLOSED', 'CLOSED'] as const).map((s) => ({ value: s, label: t(`complaints.shown.${s}`) }))}
            onChange={(v) => list.setFilter('show', v)}
          />
        </>
      }
      renderRow={(c) => (
        <ComplaintRow complaint={c}>
          <Text style={styles.muted}>
            {`${t('complaints.fields.raisedAt')}: ${formatDate(c.raisedAt)} · ${t('complaints.fields.lastAt')}: ${formatDate(c.lastUpdateAt)}`}
          </Text>
        </ComplaintRow>
      )}
      rowKey={(c) => c.id}
      data={mine.data}
      isPending={mine.isPending || (nothingOpen && any.isLoading)}
      error={mine.error}
      onRetry={() => void mine.refetch()}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={search.trim() !== '' || show === 'CLOSED'}
      onClearFilters={list.reset}
      emptyText={t(nothingOpen && any.data?.totalItems !== 0 ? 'complaints.list.noneOpen' : 'complaints.list.empty')}
      noMatchText={t('complaints.list.noMatch')}
      loadFailedText={t('complaints.list.loadFailed')}
    />
  );
}

const styles = StyleSheet.create({ muted: { color: colors.muted, fontSize: 14 } });
