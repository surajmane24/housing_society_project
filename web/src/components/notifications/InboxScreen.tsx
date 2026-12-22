'use client';

import { COMMITTEE_ROLES, useInboxItems, useMarkAllRead, useMe, type InboxItem } from '@hsp/shared/api';
import { NOTIFICATION_CATEGORIES } from '@hsp/shared/constants';
import { formatInboxTime } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import type { Column } from '@/components/list/DataTable';
import { FilterBar, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';

const INITIAL = { unreadOnly: '', category: '' };

/** S-34: my notifications, newest first, 20 a page, with unread only and Category filters and "Mark all as read" (AC-4.1, 4.4, 4.5, 4.9). */
export function InboxScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const list = useListState(INITIAL);
  const items = useInboxItems(client, list.query);
  const markAll = useMarkAllRead(client);
  const committee = (me?.roles ?? []).some((r) => (COMMITTEE_ROLES as readonly string[]).includes(r));
  const categories = NOTIFICATION_CATEGORIES.filter((c) => c !== 'COMMITTEE_ALERTS' || committee);
  const columns: Column<InboxItem>[] = [
    {
      key: 'title',
      header: t('notifications.inbox.columns.title'),
      cell: (i) => (
        <div className="flex flex-col gap-1">
          <Link
            href={`/notifications/${i.id}`}
            className={
              i.read ? 'underline-offset-4 hover:underline' : 'font-semibold underline-offset-4 hover:underline'
            }
            aria-label={t('notifications.inbox.open', { title: i.title })}
          >
            {i.title}
          </Link>
          <span className="text-muted-foreground line-clamp-2 text-sm">{i.bodyStart}</span>
          {!i.read && (
            <span>
              <Badge variant="secondary">{t('notifications.inbox.unread')}</Badge>
            </span>
          )}
        </div>
      ),
    },
    {
      key: 'flat',
      header: t('notifications.inbox.columns.flat'),
      wrap: 'nowrap',
      stackOnSmall: true,
      cell: (i) => i.flatLabel ?? '',
    },
    {
      key: 'time',
      header: t('notifications.inbox.columns.time'),
      wrap: 'nowrap',
      stackOnSmall: true,
      cell: (i) => formatInboxTime(i.createdAt),
    },
  ];
  return (
    <ListPage
      title={t('notifications.inbox.title')}
      action={
        <Button variant="outline" onClick={() => markAll.mutate()} disabled={markAll.isPending}>
          {t('notifications.inbox.markAllRead')}
        </Button>
      }
      filters={
        <FilterBar>
          <SelectFilter
            id="inbox-unread"
            label={t('notifications.inbox.unreadOnly')}
            value={list.filters.unreadOnly}
            options={[{ value: 'true', label: t('notifications.inbox.unreadOnly') }]}
            onChange={(v) => list.setFilter('unreadOnly', v)}
          />
          <SelectFilter
            id="inbox-category"
            label={t('notifications.inbox.category')}
            value={list.filters.category}
            options={categories.map((c) => ({ value: c, label: t(`notificationCategory.${c}`) }))}
            onChange={(v) => list.setFilter('category', v)}
          />
        </FilterBar>
      }
      columns={columns}
      rowKey={(i) => i.id}
      data={items.data ? { items: items.data.items, totalItems: items.data.totalItems } : undefined}
      isPending={items.isPending}
      isFetching={items.isFetching}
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
