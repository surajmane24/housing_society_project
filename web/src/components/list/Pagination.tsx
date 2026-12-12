'use client';

import { pageCount } from '@hsp/shared/list';
import { useTranslation } from 'react-i18next';
import { Button } from '@/components/ui/button';

/** Previous / next with "Page 2 of 5" and the number of entries. `page` is 0-based. */
export function Pagination({
  page,
  size,
  totalItems,
  onPage,
}: {
  page: number;
  size: number;
  totalItems: number;
  onPage: (page: number) => void;
}) {
  const { t } = useTranslation();
  const pages = pageCount(totalItems, size);
  return (
    <nav
      className="flex flex-wrap items-center justify-between gap-2"
      aria-label={t('common.pageOf', { page: page + 1, pages })}
    >
      <span className="text-muted-foreground text-sm" data-testid="list-count">
        {t('common.items', { count: totalItems })}
      </span>
      <div className="flex items-center gap-2">
        <Button variant="outline" size="sm" disabled={page <= 0} onClick={() => onPage(page - 1)}>
          {t('common.previous')}
        </Button>
        <span className="text-sm" aria-live="polite">
          {t('common.pageOf', { page: page + 1, pages })}
        </span>
        <Button variant="outline" size="sm" disabled={page + 1 >= pages} onClick={() => onPage(page + 1)}>
          {t('common.next')}
        </Button>
      </div>
    </nav>
  );
}
