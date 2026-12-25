'use client';

import { ApiError, describeError } from '@hsp/shared/api';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { FormAlert } from '@/components/form/FormAlert';
import { Button } from '@/components/ui/button';
import { cn } from '@/lib/utils';
import { DataTable, type Column } from './DataTable';
import { Pagination } from './Pagination';

/**
 * One list page for every list of the app (design section 2): title with an action, filters, the table, paging, and
 * the three states a list has besides data: loading, an error with "Try again", and "nothing" (no entries at all, or none
 * for these filters). The screen decides the columns and the filters; the state and the query come from
 * `useListState` and a query hook, so web and mobile list the same way.
 */
export function ListPage<T>({
  title,
  action,
  filters,
  columns = [],
  rowKey = () => '',
  renderRows,
  data,
  isPending,
  isFetching,
  error,
  onRetry,
  sort,
  onSort,
  page,
  size,
  onPage,
  hasFilters,
  onClearFilters,
  emptyText,
  noMatchText,
  loadFailedText,
}: {
  title: string;
  action?: ReactNode;
  filters?: ReactNode;
  /** The table: its columns and the key of a row. Not needed with `renderRows`. */
  columns?: Column<T>[];
  rowKey?: (row: T) => string;
  /** Another look than a table, e.g. the cards of a feed; everything else of the page stays the same. */
  renderRows?: (rows: T[]) => ReactNode;
  data: { items: T[]; totalItems: number } | undefined;
  isPending: boolean;
  isFetching?: boolean;
  error: unknown;
  onRetry: () => void;
  sort?: string | undefined;
  onSort?: (field: string) => void;
  page: number;
  size: number;
  onPage: (page: number) => void;
  hasFilters: boolean;
  onClearFilters: () => void;
  emptyText: string;
  noMatchText: string;
  /** What the list says when it could not be loaded (not a network problem). Every list gives its own text. */
  loadFailedText: string;
}) {
  const { t } = useTranslation();
  return (
    <section className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold">{title}</h1>
        {action}
      </div>
      {filters}
      {error && !data ? (
        <div className="flex flex-col items-start gap-3">
          <FormAlert>
            {error instanceof ApiError && error.isNetworkError ? describeError(error, t) : loadFailedText}
          </FormAlert>
          <Button variant="outline" onClick={onRetry}>
            {t('common.tryAgain')}
          </Button>
        </div>
      ) : isPending ? (
        <p className="text-muted-foreground" role="status">
          {t('common.loading')}
        </p>
      ) : data && data.items.length === 0 ? (
        <div className="flex flex-col items-start gap-3 py-6" data-testid="list-empty">
          <p className="text-muted-foreground">{hasFilters ? noMatchText : emptyText}</p>
          {hasFilters && (
            <Button variant="outline" onClick={onClearFilters}>
              {t('common.filtersCleared')}
            </Button>
          )}
        </div>
      ) : (
        data && (
          <>
            {renderRows ? (
              <div className={cn(isFetching && 'opacity-60 transition-opacity')} aria-busy={Boolean(isFetching)}>
                {renderRows(data.items)}
              </div>
            ) : (
              <DataTable
                columns={columns}
                rows={data.items}
                rowKey={rowKey}
                sort={sort}
                {...(onSort ? { onSort } : {})}
                busy={Boolean(isFetching)}
              />
            )}
            <Pagination page={page} size={size} totalItems={data.totalItems} onPage={onPage} />
          </>
        )
      )}
    </section>
  );
}
