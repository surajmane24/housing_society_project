'use client';

import { Fragment, type ReactNode } from 'react';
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
  /**
   * Hidden as a column on small screens, but its value is shown as a second line inside the first cell, so nothing the
   * person needs is lost on a phone (BUG-7). Wins over `hideOnSmall`. Never use it on the first column. A `null` value has no line.
   */
  stackOnSmall?: boolean;
  /**
   * How the cell wraps. `anywhere` (default): long unbroken text such as a name breaks inside the cell, so it never widens
   * the page (BUG-6). `nowrap`: short values that must stay in one piece (a flat label, a wing code, a number) (F-003/BUG-1).
   * `words`: a few words of our own, such as a state: a line ends between two words, never inside one (B-087).
   * It holds for the stacked line too: an amount or a date in `nowrap` is never cut there either (B-129).
   */
  wrap?: 'anywhere' | 'nowrap' | 'words';
  /** With `stackOnSmall`: show the column header before the stacked value ("Floor: 3"), for values that mean little alone. */
  stackLabel?: boolean;
  /** The header may break into lines: a long heading above short numbers. */
  wrapHeader?: boolean;
  /** Align the header and the cell to the right (money columns). */
  align?: 'right';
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
  total,
  noteBelow,
}: {
  columns: Column<T>[];
  rows: T[];
  rowKey: (row: T) => string;
  sort?: string | undefined;
  onSort?: (field: string) => void;
  busy?: boolean;
  /** A last row in bold with the totals the server sent; nothing is added up here. */
  total?: T;
  /** A note over the whole width between this row and the next one, such as days that no statement covers; null: none. */
  noteBelow?: ((row: T) => ReactNode) | undefined;
}) {
  const { t } = useTranslation();
  const hiddenOnSmall = (c: Column<T>) => Boolean(c.hideOnSmall || c.stackOnSmall);
  const stacked = columns.slice(1).filter((c) => c.stackOnSmall);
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
                  className={cn(
                    hiddenOnSmall(c) && 'hidden sm:table-cell',
                    c.align === 'right' && 'text-right',
                    c.wrapHeader && 'whitespace-normal',
                  )}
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
          {(total === undefined ? rows : [...rows, total]).map((row) => (
            <Fragment key={rowKey(row)}>
              <TableRow {...(row === total ? { className: 'font-semibold', 'data-testid': 'total-row' } : {})}>
                {columns.map((c, index) => (
                  <TableCell
                    key={c.key}
                    // long unbroken text (a name of 100 characters) wraps inside the cell instead of widening the page (BUG-6)
                    className={cn(
                      c.wrap === 'nowrap' && 'whitespace-nowrap',
                      c.wrap === 'words' && 'whitespace-normal',
                      (c.wrap ?? 'anywhere') === 'anywhere' && 'min-w-0 [overflow-wrap:anywhere]',
                      hiddenOnSmall(c) && 'hidden sm:table-cell',
                      c.align === 'right' && 'text-right',
                    )}
                  >
                    {c.cell(row)}
                    {index === 0 &&
                      stacked.map((s) => {
                        const value = s.cell(row);
                        if (value === null) return null;
                        // a stacked line always wraps, also inside a first cell that keeps its own value in one piece (F-010/BUG-4)
                        return (
                          <div
                            key={s.key}
                            className={cn(
                              'text-muted-foreground mt-1 text-xs whitespace-normal sm:hidden',
                              s.wrap !== 'words' && '[overflow-wrap:anywhere]',
                            )}
                            data-stacked={s.key}
                          >
                            {s.stackLabel && <span>{s.header}: </span>}
                            {s.wrap === 'nowrap' ? <span className="whitespace-nowrap">{value}</span> : value}
                          </div>
                        );
                      })}
                  </TableCell>
                ))}
              </TableRow>
              {noteBelow && row !== total && noteBelow(row) && (
                <TableRow data-testid="note-row">
                  <TableCell colSpan={columns.length} className="bg-secondary/50 whitespace-normal">
                    {noteBelow(row)}
                  </TableCell>
                </TableRow>
              )}
            </Fragment>
          ))}
        </TableBody>
      </Table>
    </div>
  );
}
