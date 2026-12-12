'use client';

import { PERSON_STATUSES, ROLES, usePeople, type PersonListItem } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatDate, residenceText } from '@hsp/shared/format';
import { nextSort, useListState } from '@hsp/shared/list';
import { useMe } from '@hsp/shared/api';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FilterBar, SearchFilter, SelectFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import type { Column } from '@/components/list/DataTable';
import { PersonStatusBadge } from '@/components/people/PersonStatusBadge';
import { buttonVariants } from '@/components/ui/button';

const INITIAL = { search: '', role: '', status: '', linked: '' };

/** S-5: the people of the society with search, filters, sorting and paging (AC-6.1). */
export function PeopleListScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const list = useListState(INITIAL, { defaultSort: 'name,asc' });
  const people = usePeople(client, list.query);

  const columns: Column<PersonListItem>[] = [
    {
      key: 'name',
      header: t('people.columns.name'),
      sortField: 'name',
      cell: (p) => (
        <Link
          href={`/people/${p.id}`}
          className="font-medium underline-offset-4 hover:underline"
          aria-label={t('people.open', { name: p.name })}
        >
          {p.name}
        </Link>
      ),
    },
    {
      key: 'mobile',
      header: t('people.columns.mobile'),
      stackOnSmall: true,
      cell: (p) => <span className="whitespace-nowrap">{p.maskedMobile}</span>,
    },
    {
      key: 'flat',
      header: t('people.columns.flat'),
      wrap: 'nowrap',
      cell: (p) => residenceText(p, t),
    },
    {
      key: 'roles',
      header: t('people.columns.roles'),
      stackOnSmall: true,
      cell: (p) => p.roles.map((r) => t(`roles.${r}`)).join(', '),
    },
    { key: 'status', header: t('people.columns.status'), cell: (p) => <PersonStatusBadge status={p.status} /> },
    {
      key: 'invited',
      header: t('people.columns.invited'),
      sortField: 'invitedAt',
      hideOnSmall: true,
      cell: (p) => (
        <span className="whitespace-nowrap">
          {formatDate(p.invitedAt)}
          {p.invitedByName && (
            <span className="text-muted-foreground block text-xs">
              {t('people.invitedBy', { name: p.invitedByName })}
            </span>
          )}
        </span>
      ),
    },
  ];

  return (
    <ListPage
      title={t('people.title')}
      action={
        me && hasPermission(me.permissions, 'PEOPLE_INVITE') ? (
          <Link href="/people/invite" className={buttonVariants()}>
            {t('people.invite')}
          </Link>
        ) : undefined
      }
      filters={
        <FilterBar>
          <SearchFilter
            id="people-search"
            label={t('people.searchLabel')}
            placeholder={t('people.searchPlaceholder')}
            value={list.filters.search}
            onChange={(text) => list.setFilter('search', text)}
          />
          <SelectFilter
            id="people-role"
            label={t('people.roleFilter')}
            value={list.filters.role}
            options={ROLES.map((r) => ({ value: r, label: t(`roles.${r}`) }))}
            onChange={(v) => list.setFilter('role', v)}
          />
          <SelectFilter
            id="people-status"
            label={t('people.statusFilter')}
            value={list.filters.status}
            options={PERSON_STATUSES.map((s) => ({ value: s, label: t(`member.status.${s}`) }))}
            onChange={(v) => list.setFilter('status', v)}
          />
          <SelectFilter
            id="people-linked"
            label={t('people.linkedFilter')}
            value={list.filters.linked}
            options={[
              { value: 'true', label: t('people.linkedYes') },
              { value: 'false', label: t('people.linkedNo') },
            ]}
            onChange={(v) => list.setFilter('linked', v)}
          />
        </FilterBar>
      }
      columns={columns}
      rowKey={(p) => p.id}
      data={people.data}
      isPending={people.isPending}
      isFetching={people.isFetching}
      error={people.error}
      onRetry={() => void people.refetch()}
      sort={list.sort}
      onSort={(field) => list.setSort(nextSort(list.sort, field))}
      page={list.page}
      size={list.size}
      onPage={list.setPage}
      hasFilters={list.hasFilters}
      onClearFilters={list.reset}
      emptyText={t('people.empty')}
      noMatchText={t('people.noMatch')}
      loadFailedText={t('people.loadFailed')}
    />
  );
}
