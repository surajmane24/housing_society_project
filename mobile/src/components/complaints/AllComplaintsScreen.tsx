import { useComplaints, type HandlerComplaintItem } from '@hsp/shared/api';
import { COMPLAINT_STATUSES } from '@hsp/shared/constants';
import { assigneeText, formatDate, formatDateTime } from '@hsp/shared/format';
import { nextSort, useListState } from '@hsp/shared/list';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { Stars } from '@/components/form/StarRating';
import { ChoiceFilter } from '@/components/list/Filters';
import { ListScreen } from '@/components/list/ListScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';
import { ComplaintFiguresBar, type FigureFilter } from './ComplaintFiguresBar';
import { ComplaintRow, ComplaintSearchFilter } from './ComplaintListParts';

const NO_FILTER = { search: '', status: '', assigned: '', pastTarget: '' };

/**
 * S-58 on the phone: every complaint of the society with its numbers (US-6). Category, "About", days, rating and one handler are filters of the web only
 * (AC-6.2). `initial`: the filters of a link, from the weekly summary (AC-13.11) or a number of the dashboard (F-012 AC-12.2).
 */
export function AllComplaintsScreen({ initial }: { initial?: Partial<typeof NO_FILTER> }) {
  const { t } = useTranslation();
  const list = useListState({ ...NO_FILTER, ...initial }, { base: NO_FILTER });
  const { filters, setFilter } = list;
  const complaints = useComplaints(useHspClient(), list.query);
  const label = (field: string) => t(`complaints.fields.${field}`);
  const isExactly = (filter: FigureFilter) => {
    const wanted: Record<string, string> = { ...NO_FILTER, ...filter };
    return Object.entries(filters).every(([name, value]) => value === wanted[name]);
  };
  return (
    <ListScreen<HandlerComplaintItem>
      title={t('complaints.all')}
      filters={
        <>
          <ComplaintFiguresBar
            isChosen={isExactly}
            onChoose={(filter) => list.setFilters({ ...NO_FILTER, ...filter })}
          />
          <ComplaintSearchFilter
            placeholder={t('complaints.list.searchAll')}
            value={filters.search}
            onChange={(v) => setFilter('search', v)}
          />
          <ChoiceFilter
            testID="filter-status"
            label={label('status')}
            allLabel={t('common.all')}
            value={filters.status}
            options={COMPLAINT_STATUSES.map((s) => ({ value: s, label: t(`complaintStatus.${s}`) }))}
            onChange={(v) => setFilter('status', v)}
          />
          <ChoiceFilter
            testID="filter-assigned"
            label={t('complaints.list.assigned')}
            allLabel={t('common.all')}
            value={filters.assigned}
            options={[
              { value: 'ME', label: t('complaints.list.assignedMe') },
              { value: 'NONE', label: t('complaints.list.assignedNone') },
            ]}
            onChange={(v) => setFilter('assigned', v)}
          />
          <ChoiceFilter
            testID="filter-past-target"
            label={label('solveBy')}
            allLabel={t('common.all')}
            value={filters.pastTarget}
            options={[{ value: 'true', label: t('complaints.list.pastTarget') }]}
            onChange={(v) => setFilter('pastTarget', v)}
          />
        </>
      }
      sortOptions={[
        { field: 'raisedAt', label: label('raisedAt') },
        { field: 'solveBy', label: label('solveBy') },
      ]}
      renderRow={(c) => (
        <ComplaintRow complaint={c}>
          <Text style={styles.text}>{`${label('raisedAt')}: ${formatDate(c.raisedAt)}, ${c.raisedBy.name}`}</Text>
          <Text style={styles.text}>{`${label('assignee')}: ${assigneeText(c, t)}`}</Text>
          <Text style={styles.text}>{`${label('solveBy')}: ${formatDateTime(c.solveBy)}`}</Text>
          {c.pastTarget ? <Text style={styles.late}>{t('complaints.figures.pastTarget')}</Text> : null}
          <Text style={styles.text}>{`${label('comments')}: ${c.commentCount}`}</Text>
          {typeof c.ratingStars === 'number' ? <Stars stars={c.ratingStars} /> : null}
        </ComplaintRow>
      )}
      rowKey={(c) => c.id}
      data={complaints.data}
      isPending={complaints.isPending}
      error={complaints.error}
      onRetry={() => void complaints.refetch()}
      sort={list.sort}
      onSort={(field) => list.setSort(nextSort(list.sort, field))}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={list.hasFilters}
      onClearFilters={list.reset}
      emptyText={t('complaints.list.emptyAll')}
      noMatchText={t('complaints.list.noMatch')}
      loadFailedText={t('complaints.list.loadFailed')}
    />
  );
}

const styles = StyleSheet.create({
  text: { color: colors.muted, fontSize: 14 },
  late: { color: colors.text, fontSize: 14, fontWeight: '700' },
});
