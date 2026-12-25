'use client';

import { isRefused, NOTICE_READ_FILTERS, useNoticeReads, useSeenNotice, type NoticeReadRow } from '@hsp/shared/api';
import { formatDateTime } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import type { Column } from '@/components/list/DataTable';
import { FilterBar, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { buttonVariants } from '@/components/ui/button';
import { NoticeSearchFilter } from './NoticeFilters';
import { NoticeReadLine } from './NoticeReadLine';
import { NoticeTitle } from './NoticeText';
import { NoticeUnavailable } from './NoticeUnavailable';

const INITIAL = { search: '', show: '' };

/** S-54: who has read a notice and who has not, for the committee (F-008 AC-11.2, 11.3). No mobile number and no e-mail address: the server sends none. */
export function NoticeReadsScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const list = useListState(INITIAL);
  const reads = useNoticeReads(client, id, list.query);
  // the title is known when the person comes from the notice; asking for it here would be a reading of it
  const title = useSeenNotice(client, id)?.title;
  if (isRefused(reads.error)) return <NoticeUnavailable error={reads.error} />;

  const columns: Column<NoticeReadRow>[] = [
    { key: 'name', header: t('notices.reads.name'), cell: (r) => <span className="font-medium">{r.name}</span> },
    {
      key: 'flat',
      header: t('notices.reads.flat'),
      stackOnSmall: true,
      cell: (r) => r.flats.join(', ') || '—',
    },
    {
      key: 'relation',
      header: t('notices.reads.relation'),
      stackOnSmall: true,
      cell: (r) => r.relations.map((name) => t(`notices.reads.relations.${name}`)).join(', '),
    },
    {
      key: 'read',
      header: t('notices.reads.read'),
      stackOnSmall: true,
      cell: (r) =>
        r.readAt
          ? t(r.beforeLastUpdate ? 'notices.reads.readAtBeforeUpdate' : 'notices.reads.readAt', {
              time: formatDateTime(r.readAt),
            })
          : t('notices.reads.notRead'),
    },
  ];

  return (
    <ListPage
      title={t('notices.reads.open')}
      action={
        <Link href={`/notices/${id}`} className={buttonVariants({ variant: 'outline' })}>
          {t('notices.reads.back')}
        </Link>
      }
      filters={
        <>
          {title && (
            <p className="font-medium" data-testid="reads-title">
              <NoticeTitle title={title} />
            </p>
          )}
          <NoticeReadLine id={id} />
          <FilterBar>
            <NoticeSearchFilter
              placeholder={t('notices.reads.searchPlaceholder')}
              value={list.filters.search}
              onChange={(v) => list.setFilter('search', v)}
            />
            <SelectFilter
              id="reads-show"
              label={t('notices.reads.show')}
              value={list.filters.show}
              options={NOTICE_READ_FILTERS.map((f) => ({ value: f, label: t(`notices.reads.filter.${f}`) }))}
              onChange={(v) => list.setFilter('show', v)}
            />
          </FilterBar>
        </>
      }
      columns={columns}
      rowKey={(r) => r.memberId}
      data={reads.data}
      isPending={reads.isPending}
      isFetching={reads.isFetching}
      error={reads.error}
      onRetry={() => void reads.refetch()}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={list.hasFilters}
      onClearFilters={list.reset}
      emptyText={t('notices.reads.empty')}
      noMatchText={t('notices.reads.noMatch')}
      loadFailedText={t('notices.reads.loadFailed')}
    />
  );
}
