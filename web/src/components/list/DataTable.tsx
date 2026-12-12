'use client';

import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';
import { cn } from '@/lib/utils';

export interface Column<T> {
  key: string;
  header: string;
  /** The name the server sorts by. Without it the column is not sortable. */
  sortField?: string;
  /** Hidden on small screens, so the table fits a phone without sideways scrolling. */
  hideOnSmall?: boolean;
  cell: (row: T) => ReactNode;
}

/** A table of one page of rows with sortable headers. `sort` is `field,asc` or `field,desc`. Generic: used by every list. */
export function DataTable<T>({
  columns,
  rows,
  rowKey,
  sort,
  onSort,
  busy,
}: {
  columns: Column<T>[];
  rows: T[];
  rowKey: (row: T) => string;
  sort?: string | undefined;
  onSort?: (field: string) => void;
  busy?: boolean;
}) {
  const { t } = useTranslation();
  return (
    <div className={cn(busy && 'opacity-60 transition-opacity')} aria-busy={busy}>
      <Table>
        <TableHeader>
          <TableRow>
            {columns.map((c) => {
              const direction = c.sortField && sort?.startsWith(`${c.sortField},`) ? sort.split(',')[1] : undefined;
              return (
                <TableHead
                  key={c.key}
                  className={cn(c.hideOnSmall && 'hidden sm:table-cell')}
                  aria-sort={direction === 'asc' ? 'ascending' : direction === 'desc' ? 'descending' : undefined}
                >
                  {c.sortField && onSort ? (
                    <button
                      type="button"
                      className="hover:text-foreground inline-flex items-center gap-1 font-medium"
                      aria-label={t('common.sortBy', { field: c.header })}
                      onClick={() => onSort(c.sortField!)}
                    >
                      {c.header}
                      <span aria-hidden="true">{direction === 'asc' ? '▲' : direction === 'desc' ? '▼' : ''}</span>
                    </button>
                  ) : (
                    c.header
                  )}
                </TableHead>
              );
            })}
          </TableRow>
        </TableHeader>
        <TableBody>
          {rows.map((row) => (
            <TableRow key={rowKey(row)}>
              {columns.map((c) => (
                <TableCell key={c.key} className={cn(c.hideOnSmall && 'hidden sm:table-cell')}>
                  {c.cell(row)}
                </TableCell>
              ))}
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </div>
  );
}
