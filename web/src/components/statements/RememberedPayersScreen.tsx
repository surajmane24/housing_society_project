'use client';

import {
  describeError,
  STATEMENT_SEARCH_MAX,
  useDeleteRememberedPayer,
  useRememberedPayers,
  type RememberedPayer,
} from '@hsp/shared/api';
import { formatDateOnly } from '@hsp/shared/format';
import { nextSort, useListState } from '@hsp/shared/list';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { FormAlert } from '@/components/form/FormAlert';
import type { Column } from '@/components/list/DataTable';
import { FilterBar, SearchFilter } from '@/components/list/FilterBar';
import { ListPage } from '@/components/list/ListPage';
import { BackToStatements } from '@/components/statements/BackToStatements';
import { PlainLine } from '@/components/text/PlainText';
import { Button } from '@/components/ui/button';

const INITIAL = { search: '' };

/** S-67: who pays for which flat, as HSP learned it from recorded lines; search and forget (AC-8.5). */
export function RememberedPayersScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const list = useListState(INITIAL, { defaultSort: 'lastUsedOn,desc' });
  const payers = useRememberedPayers(client, list.query);
  const remove = useDeleteRememberedPayer(client);
  const [failure, setFailure] = useState<unknown>(null);
  const flat = (p: RememberedPayer) => p.flat.label ?? t('statements.flatDeleted');

  const columns: Column<RememberedPayer>[] = [
    {
      key: 'payer',
      header: t('statements.payers.payer'),
      sortField: 'payer',
      cell: (p) => (
        <span id={`payer-${p.id}`} className="font-medium">
          <PlainLine text={p.payer} />
        </span>
      ),
    },
    { key: 'flat', header: t('statements.payers.flat'), wrap: 'nowrap', cell: flat },
    {
      key: 'lastUsedOn',
      header: t('statements.payers.lastUsed'),
      sortField: 'lastUsedOn',
      stackOnSmall: true,
      stackLabel: true,
      wrap: 'nowrap',
      cell: (p) => formatDateOnly(p.lastUsedOn),
    },
    {
      key: 'sure',
      header: t('statements.payers.certainty'),
      stackOnSmall: true,
      wrap: 'words',
      cell: (p) => t(p.sure ? 'statements.payers.sure' : 'statements.payers.hint'),
    },
    {
      key: 'actions',
      header: t('statements.payers.actions'),
      wrap: 'nowrap',
      cell: (p) => (
        <ConfirmDialog
          trigger={
            <Button
              size="sm"
              variant="outline"
              aria-label={`${t('statements.payers.delete')} ${flat(p)}`}
              aria-describedby={`payer-${p.id}`}
            >
              {t('statements.payers.delete')}
            </Button>
          }
          title={t('statements.payers.deleteTitle')}
          description={t('statements.payers.deleteText', { flat: flat(p) })}
          confirmLabel={t('statements.payers.deleteConfirm')}
          cancelLabel={t('common.cancel')}
          onConfirm={() => {
            setFailure(null);
            remove.mutate({ id: p.id, version: p.version }, { onError: setFailure });
          }}
        />
      ),
    },
  ];

  return (
    <div className="flex flex-col gap-4">
      {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
      <ListPage
        title={t('statements.payers.title')}
        action={<BackToStatements />}
        filters={
          <>
            <p className="text-muted-foreground text-sm">{t('statements.payers.intro')}</p>
            <FilterBar>
              <SearchFilter
                id="search"
                label={t('statements.payers.searchLabel')}
                placeholder={t('statements.payers.searchPlaceholder')}
                maxLength={STATEMENT_SEARCH_MAX}
                value={list.filters.search}
                onChange={(v) => list.setFilter('search', v)}
              />
            </FilterBar>
          </>
        }
        columns={columns}
        rowKey={(p) => p.id}
        data={payers.data}
        isPending={payers.isPending}
        isFetching={payers.isFetching}
        error={payers.error}
        onRetry={() => void payers.refetch()}
        sort={list.sort}
        onSort={(field) => list.setSort(nextSort(list.sort, field))}
        page={list.page}
        size={list.size}
        onPage={list.setPage}
        hasFilters={list.hasFilters}
        onClearFilters={list.reset}
        emptyText={t('statements.payers.empty')}
        noMatchText={t('statements.payers.noMatch')}
        loadFailedText={t('statements.payers.loadFailed')}
      />
    </div>
  );
}
