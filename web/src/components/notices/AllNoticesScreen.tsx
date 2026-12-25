'use client';

import { useAllNotices, useMe, type NoticeListItem } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { NOTICE_STATES } from '@hsp/shared/constants';
import { formatDate, formatDateOnly } from '@hsp/shared/format';
import { nextSort, useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import type { Column } from '@/components/list/DataTable';
import { FilterBar, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { buttonVariants } from '@/components/ui/button';
import { NoticeMarks, NoticeStateBadge } from './NoticeBadges';
import { NoticeCategoryFilter, NoticeSearchFilter } from './NoticeFilters';
import { NoticeTitle } from './NoticeText';

const INITIAL = { search: '', status: '', category: '' };

/** S-52: the notices of every status for the committee (F-008 US-7); newest first, a draft by its last change. */
export function AllNoticesScreen() {
  const { t } = useTranslation();
  const list = useListState(INITIAL, { defaultSort: 'publishedAt,desc' });
  const client = useHspClient();
  const me = useMe(client).data;
  const notices = useAllNotices(client, list.query);
  const label = (field: string) => t(`notices.fields.${field}`);

  const columns: Column<NoticeListItem>[] = [
    {
      key: 'title',
      header: label('title'),
      cell: (n) => (
        <div className="flex flex-col items-start gap-1">
          <Link href={`/notices/${n.id}`} className="font-medium underline-offset-4 hover:underline">
            <NoticeTitle title={n.title} />
          </Link>
          <NoticeMarks notice={n} />
        </div>
      ),
    },
    {
      key: 'category',
      header: label('category'),
      stackOnSmall: true,
      cell: (n) => <span className="[overflow-wrap:normal]">{t(`noticeCategory.${n.category}`)}</span>,
    },
    {
      key: 'state',
      header: label('status'),
      stackOnSmall: true,
      cell: (n) => <NoticeStateBadge state={n.state} />,
    },
    {
      key: 'publishedAt',
      header: label('publishedAt'),
      sortField: 'publishedAt',
      stackOnSmall: true,
      cell: (n) => (
        <span className="[overflow-wrap:normal]">
          {n.publishedAt ? formatDate(n.publishedAt) : t('notices.list.notPublished')}
        </span>
      ),
    },
    {
      key: 'showUntil',
      header: label('showUntil'),
      stackOnSmall: true,
      stackLabel: true,
      cell: (n) => <span className="[overflow-wrap:normal]">{n.showUntil ? formatDateOnly(n.showUntil) : '–'}</span>,
    },
    {
      key: 'files',
      header: label('files'),
      stackOnSmall: true,
      stackLabel: true,
      align: 'right',
      cell: (n) => n.files,
    },
    ...(me && hasPermission(me.permissions, 'NOTICE_READS_VIEW')
      ? [
          {
            key: 'read',
            header: label('read'),
            stackOnSmall: true,
            stackLabel: true,
            cell: (n: NoticeListItem) => (n.read ? t('notices.list.readCount', { ...n.read }) : '–'),
          },
        ]
      : []),
  ];

  return (
    <ListPage
      title={t('notices.all')}
      action={
        <div className="flex flex-wrap gap-3">
          <Link href="/notices" className={buttonVariants({ variant: 'outline' })}>
            {t('notices.back')}
          </Link>
          <Link href="/notices/new" className={buttonVariants()}>
            {t('notices.new')}
          </Link>
        </div>
      }
      filters={
        <FilterBar>
          <NoticeSearchFilter
            placeholder={t('notices.list.searchPlaceholder')}
            value={list.filters.search}
            onChange={(v) => list.setFilter('search', v)}
          />
          <SelectFilter
            id="notices-status"
            label={label('status')}
            value={list.filters.status}
            options={NOTICE_STATES.map((s) => ({ value: s, label: t(`noticeState.${s}`) }))}
            onChange={(v) => list.setFilter('status', v)}
          />
          <NoticeCategoryFilter value={list.filters.category} onChange={(v) => list.setFilter('category', v)} />
        </FilterBar>
      }
      columns={columns}
      rowKey={(n) => n.id}
      data={notices.data}
      isPending={notices.isPending}
      isFetching={notices.isFetching}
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
