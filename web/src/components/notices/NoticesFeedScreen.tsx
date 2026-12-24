'use client';

import { isNotLinked, useMe, useNoticeFeed } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { TickField } from '@/components/form/TickField';
import { FilterBar } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { buttonVariants } from '@/components/ui/button';
import { FeedList } from './FeedList';
import { NoticeCategoryFilter, NoticeSearchFilter } from './NoticeFilters';
import { NoticesNotLinked } from './NoticeUnavailable';

const INITIAL = { search: '', category: '', unreadOnly: '' };

/** S-50: the live notices for every reader, also for a manager (F-008 US-8). The committee comes from here to its own list and form. */
export function NoticesFeedScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const list = useListState(INITIAL);
  const feed = useNoticeFeed(client, list.query);
  const manages = Boolean(me && hasPermission(me.permissions, 'NOTICES_MANAGE'));
  if (isNotLinked(feed.error)) return <NoticesNotLinked />;
  return (
    <ListPage
      title={t('notices.title')}
      action={
        manages && (
          <div className="flex flex-wrap gap-3">
            <Link href="/notices/all" className={buttonVariants({ variant: 'outline' })}>
              {t('notices.all')}
            </Link>
            <Link href="/notices/new" className={buttonVariants()}>
              {t('notices.new')}
            </Link>
          </div>
        )
      }
      filters={
        <FilterBar>
          <NoticeSearchFilter
            placeholder={t('notices.list.searchPlaceholder')}
            value={list.filters.search}
            onChange={(v) => list.setFilter('search', v)}
          />
          <NoticeCategoryFilter value={list.filters.category} onChange={(v) => list.setFilter('category', v)} />
          <div className="flex items-center sm:pt-5">
            <TickField
              id="notices-unread"
              label={t('notices.list.unreadOnly')}
              checked={list.filters.unreadOnly !== ''}
              onChange={(on) => list.setFilter('unreadOnly', on ? 'true' : '')}
            />
          </div>
        </FilterBar>
      }
      renderRows={(items) => <FeedList items={items} />}
      data={feed.data}
      isPending={feed.isPending}
      isFetching={feed.isFetching}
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
