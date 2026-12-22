'use client';

import { useFlats, useMe, useNotificationLog, type NotificationLogItem } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { DELIVERY_STATUSES, NOTIFICATION_CATEGORIES, NOTIFICATION_TYPES } from '@hsp/shared/constants';
import { formatDateTime } from '@hsp/shared/format';
import { useListState } from '@hsp/shared/list';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import type { Column } from '@/components/list/DataTable';
import { DateFilter, FilterBar, SearchFilter, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { Badge } from '@/components/ui/badge';

const INITIAL = { type: '', category: '', status: '', flatId: '', from: '', to: '', search: '' };

/** The Channels of one row as short chips: "Push: Sent", "E-mail: Skipped (No confirmed e-mail)". */
export function DeliveryChips({ deliveries }: { deliveries: NotificationLogItem['deliveries'] }) {
  const { t } = useTranslation();
  return (
    <ul className="flex flex-wrap gap-1">
      {deliveries.map((d) => (
        <li key={d.channel}>
          <Badge variant={d.status === 'FAILED' ? 'destructive' : 'secondary'}>
            {t(`notificationLog.channel.${d.channel}`)}: {t(`deliveryStatus.${d.status}`)}
            {d.reason ? ` (${t(`deliveryReason.${d.reason}`)})` : ''}
          </Badge>
        </li>
      ))}
    </ul>
  );
}

/** Choose a flat by typing a part of its label; the matching flats are offered in a list. */
function FlatFilter({ value, onChange }: { value: string; onChange: (flatId: string) => void }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const [text, setText] = useState('');
  const flats = useFlats(client, { search: text, size: 20, sort: 'label,asc' }, text !== '' || value !== '');
  const options = (flats.data?.items ?? []).map((f) => ({ value: f.id, label: f.label }));
  return (
    <div className="flex flex-col gap-3 sm:flex-row sm:items-end">
      <SearchFilter
        id="log-flat-search"
        label={t('notificationLog.flat')}
        placeholder={t('notificationLog.flatPlaceholder')}
        value={text}
        onChange={setText}
      />
      {(options.length > 0 || value !== '') && (
        <SelectFilter
          id="log-flat"
          label={t('notificationLog.flat')}
          value={value}
          options={options}
          onChange={onChange}
        />
      )}
    </div>
  );
}

/** S-39 (US-13): the notification log of the society, newest first, 20 a page, with its filters and the search by Recipient name (AC-13.1, 13.2). */
export function NotificationLogScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const list = useListState(INITIAL);
  const log = useNotificationLog(client, list.query);
  // the Treasurer sees only money and committee alerts (AC-13.2); the Society Admin sees every Category
  const all = hasPermission(me?.permissions ?? [], 'NOTIFICATION_LOG_VIEW_ALL');
  const categories = NOTIFICATION_CATEGORIES.filter((c) => all || c === 'BILLS_PAYMENTS' || c === 'COMMITTEE_ALERTS');
  // BUG-4: on a phone the time is the only column; type (the link), flat, Recipient and Channels are lines under it, so
  // nothing breaks letter by letter or is cut off (the DataTable stackOnSmall pattern of the other lists)
  const columns: Column<NotificationLogItem>[] = [
    {
      key: 'when',
      header: t('notificationLog.columns.when'),
      wrap: 'nowrap',
      cell: (n) => formatDateTime(n.createdAt),
    },
    {
      key: 'type',
      header: t('notificationLog.columns.type'),
      // T-END: a type name is short and fixed; one line from sm up ("Dues reminder" no longer breaks); stacked on a phone it wraps
      wrap: 'nowrap',
      stackOnSmall: true,
      cell: (n) => (
        <Link
          href={`/notification-log/${n.id}`}
          // T-END (tester 11.6.1): visibly a link (underlined, as the other list links' font weight) and a visible keyboard focus
          className="focus-visible:ring-ring rounded-sm font-medium underline underline-offset-4 outline-none focus-visible:ring-2"
          aria-label={t('notificationLog.open', {
            type: t(`notificationType.${n.type}`, { defaultValue: n.type }),
            name: n.recipientName,
          })}
        >
          {t(`notificationType.${n.type}`, { defaultValue: n.type })}
        </Link>
      ),
    },
    {
      key: 'flat',
      header: t('notificationLog.columns.flat'),
      wrap: 'nowrap',
      stackOnSmall: true,
      cell: (n) => n.flatLabel ?? '',
    },
    {
      key: 'recipient',
      header: t('notificationLog.columns.recipient'),
      stackOnSmall: true,
      stackLabel: true,
      cell: (n) => n.recipientName,
    },
    {
      key: 'channels',
      header: t('notificationLog.columns.channels'),
      stackOnSmall: true,
      cell: (n) => <DeliveryChips deliveries={n.deliveries} />,
    },
  ];
  return (
    <ListPage
      title={t('notificationLog.title')}
      filters={
        <div className="flex flex-col gap-3">
          <p className="text-muted-foreground text-sm">{t('notificationLog.intro')}</p>
          <FilterBar>
            <SearchFilter
              id="log-search"
              label={t('notificationLog.searchLabel')}
              placeholder={t('notificationLog.searchPlaceholder')}
              value={list.filters.search}
              onChange={(v) => list.setFilter('search', v)}
            />
            <SelectFilter
              id="log-type"
              label={t('notificationLog.type')}
              value={list.filters.type}
              options={NOTIFICATION_TYPES.map((c) => ({ value: c, label: t(`notificationType.${c}`) }))}
              onChange={(v) => list.setFilter('type', v)}
            />
            <SelectFilter
              id="log-category"
              label={t('notificationLog.category')}
              value={list.filters.category}
              options={categories.map((c) => ({ value: c, label: t(`notificationCategory.${c}`) }))}
              onChange={(v) => list.setFilter('category', v)}
            />
            <SelectFilter
              id="log-status"
              label={t('notificationLog.status')}
              value={list.filters.status}
              options={DELIVERY_STATUSES.map((c) => ({ value: c, label: t(`deliveryStatus.${c}`) }))}
              onChange={(v) => list.setFilter('status', v)}
            />
            <DateFilter
              id="log-from"
              label={t('notificationLog.from')}
              value={list.filters.from}
              onChange={(v) => list.setFilter('from', v)}
            />
            <DateFilter
              id="log-to"
              label={t('notificationLog.to')}
              value={list.filters.to}
              onChange={(v) => list.setFilter('to', v)}
            />
          </FilterBar>
          <FlatFilter value={list.filters.flatId} onChange={(v) => list.setFilter('flatId', v)} />
        </div>
      }
      columns={columns}
      rowKey={(n) => n.id}
      data={log.data ? { items: log.data.items, totalItems: log.data.totalItems } : undefined}
      isPending={log.isPending}
      isFetching={log.isFetching}
      error={log.error}
      onRetry={() => void log.refetch()}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={list.hasFilters}
      onClearFilters={list.reset}
      emptyText={t('notificationLog.empty')}
      noMatchText={t('notificationLog.noMatch')}
      loadFailedText={t('notificationLog.loadFailed')}
    />
  );
}
