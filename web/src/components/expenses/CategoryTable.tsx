'use client';

import type { SpentInCategory } from '@hsp/shared/api';
import { formatInr } from '@hsp/shared/format';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';

/**
 * Counted expenses by category with the total the server gives; nothing is added up here. Used by the expense summary, the dashboard and the
 * report of a year. `hrefOf`: the list behind a category; `total.count` is left out where the server gives none.
 */
export function CategoryTable({
  rows,
  total,
  hrefOf,
  testId,
  totalTestId,
}: {
  rows: readonly SpentInCategory[];
  total: { count?: number; amount: string };
  hrefOf?: (category: string) => string;
  testId: string;
  totalTestId: string;
}) {
  const { t } = useTranslation();
  return (
    <Table data-testid={testId}>
      <TableHeader>
        <TableRow>
          <TableHead className="px-1 sm:px-3">{t('expenses.fields.category')}</TableHead>
          <TableHead className="px-1 text-right sm:px-3">{t('expenses.summary.count')}</TableHead>
          <TableHead className="px-1 text-right sm:px-3">{t('expenses.fields.amount')}</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {rows.map((r) => {
          const category = t(`expenses.category.${r.category}`);
          return (
            <TableRow key={r.category}>
              <TableCell className="px-1 sm:px-3">
                {hrefOf ? (
                  <Link
                    href={hrefOf(r.category)}
                    className="font-medium underline decoration-1 underline-offset-4 hover:decoration-2"
                    aria-label={t('expenses.summary.openCategory', { category })}
                  >
                    {category}
                  </Link>
                ) : (
                  category
                )}
              </TableCell>
              <TableCell className="px-1 text-right sm:px-3">{r.count}</TableCell>
              <TableCell className="px-1 text-right whitespace-nowrap sm:px-3">{formatInr(r.amount)}</TableCell>
            </TableRow>
          );
        })}
        <TableRow className="font-semibold" data-testid={totalTestId}>
          <TableCell className="px-1 sm:px-3">{t('expenses.summary.total')}</TableCell>
          <TableCell className="px-1 text-right sm:px-3">{total.count}</TableCell>
          <TableCell className="px-1 text-right whitespace-nowrap sm:px-3">{formatInr(total.amount)}</TableCell>
        </TableRow>
      </TableBody>
    </Table>
  );
}
