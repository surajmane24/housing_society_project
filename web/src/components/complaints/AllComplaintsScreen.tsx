'use client';

import { useComplaintHandlers, useComplaints, type HandlerComplaintItem } from '@hsp/shared/api';
import { COMPLAINT_CATEGORIES, COMPLAINT_RATING_FILTERS, COMPLAINT_STATUSES } from '@hsp/shared/constants';
import { complaintAbout, complaintNumber, complaintStatusText, formatDate, formatDateTime } from '@hsp/shared/format';
import { nextSort, useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { CheckboxGroup } from '@/components/form/CheckboxGroup';
import { Stars } from '@/components/form/StarRating';
import { TickField } from '@/components/form/TickField';
import type { Column } from '@/components/list/DataTable';
import { DateFilter, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { PlainLine } from '@/components/text/PlainText';
import { ComplaintFiguresBar, type FigureFilter } from './ComplaintFiguresBar';
import { ComplaintSearchFilter } from './ComplaintSearchFilter';

const NO_FILTER = {
  search: '',
  status: '',
  category: '',
  about: '',
  assigned: '',
  pastTarget: '',
  from: '',
  to: '',
  rating: '',
};

/** S-58: every complaint of the society with its filters and numbers (US-6). `pastTarget`: opened from the weekly summary (AC-13.4). */
export function AllComplaintsScreen({ pastTarget = false }: { pastTarget?: boolean }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const list = useListState(pastTarget ? { ...NO_FILTER, pastTarget: 'true' } : NO_FILTER, { base: NO_FILTER });
  const { filters, setFilter } = list;
  const complaints = useComplaints(client, list.query);
  const handlers = useComplaintHandlers(client).data ?? [];
  const isExactly = (filter: FigureFilter) => {
    const wanted: Record<string, string> = { ...NO_FILTER, ...filter };
    return Object.entries(filters).every(([name, value]) => value === wanted[name]);
  };

  const columns: Column<HandlerComplaintItem>[] = [
    {
      key: 'complaint',
      header: t('complaints.fields.number'),
      cell: (c) => (
        <div className="flex flex-col gap-1">
          <Link href={`/complaints/${c.id}`} className="font-medium underline-offset-4 hover:underline">
            {complaintNumber(c.number)}{' '}
            {c.title ? <PlainLine text={c.title} /> : <i>{t('complaints.list.titleRemoved')}</i>}
          </Link>
          <span className="text-muted-foreground text-xs">
            {`${t(`complaintCategory.${c.category}`)} · ${complaintAbout(c, t)}`}
          </span>
        </div>
      ),
    },
    {
      key: 'raised',
      header: t('complaints.fields.raisedAt'),
      sortField: 'raisedAt',
      stackOnSmall: true,
      stackLabel: true,
      cell: (c) => (
        <>
          {formatDate(c.raisedAt)}
          {', '}
          <PlainLine text={c.raisedBy.name} />
        </>
      ),
    },
    {
      key: 'status',
      header: t('complaints.fields.status'),
      stackOnSmall: true,
      stackLabel: true,
      cell: (c) => (
        <>
          {complaintStatusText(c, t)}
          {typeof c.ratingStars === 'number' && (
            <span className="block text-xs">
              <Stars stars={c.ratingStars} />
            </span>
          )}
        </>
      ),
    },
    {
      key: 'assignee',
      header: t('complaints.fields.assignee'),
      stackOnSmall: true,
      stackLabel: true,
      // wide enough for "Unassigned", which would else be cut inside the word
      cell: (c) => (
        <span className="sm:block sm:min-w-20">
          <PlainLine
            text={
              c.assignee?.name ??
              (c.wasAssignedTo
                ? t('complaints.handler.unassignedWas', { name: c.wasAssignedTo })
                : t('complaints.handler.unassigned'))
            }
          />
        </span>
      ),
    },
    {
      key: 'solveBy',
      header: t('complaints.fields.solveBy'),
      sortField: 'solveBy',
      stackOnSmall: true,
      stackLabel: true,
      cell: (c) => (
        <>
          {formatDateTime(c.solveBy)}
          {c.pastTarget && <strong className="block">{t('complaints.figures.pastTarget')}</strong>}
        </>
      ),
    },
    {
      key: 'comments',
      header: t('complaints.fields.comments'),
      stackOnSmall: true,
      stackLabel: true,
      cell: (c) => c.commentCount,
    },
  ];

  const status = filters.status ? filters.status.split(',') : [];
  return (
    <ListPage
      title={t('complaints.all')}
      filters={
        <>
          <ComplaintFiguresBar
            isChosen={isExactly}
            onChoose={(filter) => list.setFilters({ ...NO_FILTER, ...filter })}
          />
          <div className="grid gap-3 sm:grid-cols-3">
            <div className="sm:col-span-3">
              <ComplaintSearchFilter
                placeholder={t('complaints.list.searchAll')}
                value={filters.search}
                onChange={(v) => setFilter('search', v)}
              />
            </div>
            <div className="sm:col-span-3">
              <CheckboxGroup
                id="complaints-status"
                legend={t('complaints.fields.status')}
                options={COMPLAINT_STATUSES.map((s) => ({ value: s, label: t(`complaintStatus.${s}`) }))}
                value={status}
                onChange={(chosen) =>
                  setFilter('status', COMPLAINT_STATUSES.filter((s) => chosen.includes(s)).join(','))
                }
              />
            </div>
            <SelectFilter
              id="complaints-category"
              label={t('complaints.fields.category')}
              value={filters.category}
              options={COMPLAINT_CATEGORIES.map((c) => ({ value: c, label: t(`complaintCategory.${c}`) }))}
              onChange={(v) => setFilter('category', v)}
            />
            <SelectFilter
              id="complaints-about"
              label={t('complaints.fields.about')}
              value={filters.about}
              options={[
                { value: 'FLAT', label: t('complaints.fields.flat') },
                { value: 'COMMON_AREA', label: t('complaints.commonArea') },
              ]}
              onChange={(v) => setFilter('about', v)}
            />
            <SelectFilter
              id="complaints-assigned"
              label={t('complaints.list.assigned')}
              value={filters.assigned}
              options={[
                { value: 'ME', label: t('complaints.list.assignedMe') },
                { value: 'NONE', label: t('complaints.list.assignedNone') },
                ...handlers.map((h) => ({ value: h.memberId, label: h.name })),
              ]}
              onChange={(v) => setFilter('assigned', v)}
            />
            <DateFilter
              id="complaints-from"
              label={t('complaints.list.from')}
              value={filters.from}
              onChange={(v) => setFilter('from', v)}
            />
            <DateFilter
              id="complaints-to"
              label={t('complaints.list.to')}
              value={filters.to}
              onChange={(v) => setFilter('to', v)}
            />
            <SelectFilter
              id="complaints-rating"
              label={t('complaints.fields.rating')}
              value={filters.rating}
              options={COMPLAINT_RATING_FILTERS.map((r) => ({ value: r, label: t(`complaints.ratingFilter.${r}`) }))}
              onChange={(v) => setFilter('rating', v)}
            />
            <TickField
              id="complaints-past-target"
              label={t('complaints.list.pastTarget')}
              checked={filters.pastTarget !== ''}
              onChange={(on) => setFilter('pastTarget', on ? 'true' : '')}
            />
          </div>
        </>
      }
      columns={columns}
      rowKey={(c) => c.id}
      sort={list.sort}
      onSort={(field) => list.setSort(nextSort(list.sort, field))}
      data={complaints.data}
      isPending={complaints.isPending}
      isFetching={complaints.isFetching}
      error={complaints.error}
      onRetry={() => void complaints.refetch()}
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
