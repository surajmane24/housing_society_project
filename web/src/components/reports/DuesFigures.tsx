'use client';

import type { DuesOverview } from '@hsp/shared/api';
import { DASHBOARD_LINKS } from '@hsp/shared/constants';
import { formatDateTime, formatInr } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { Figure, FigureList } from '@/components/list/Figure';
import { flatsText, leadsTo } from './reportTexts';

/** What all flats owe today: total dues, overdue with its four rows, advances. On the dashboard and in the report of a year (F-012 AC-4.7, 6.1). */
export function DuesFigures({ dues, asOf }: { dues: DuesOverview; asOf: string }) {
  const { t } = useTranslation();
  const links = DASHBOARD_LINKS;
  return (
    <div className="flex flex-col gap-3" data-testid="dues-today">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h3 className="font-semibold">{t('dashboard.today')}</h3>
        <p className="text-muted-foreground text-sm">{t('dashboard.asOf', { at: formatDateTime(asOf) })}</p>
      </div>
      <FigureList>
        <Figure
          testId="dues-total"
          label={t('dashboard.collections.totalDues')}
          value={formatInr(dues.total.amount)}
          sub={flatsText(dues.total.flats, t)}
          link={leadsTo(links.totalDues.to(), 'totalDues', t)}
        />
        <Figure
          testId="dues-overdue"
          label={t('dues.overdueTitle')}
          value={formatInr(dues.overdue.amount)}
          sub={flatsText(dues.overdue.flats, t)}
          link={leadsTo(links.overdue.to(), 'overdue', t)}
        />
        <Figure
          testId="dues-advances"
          label={t('dashboard.collections.advances')}
          value={formatInr(dues.advance.amount)}
          sub={flatsText(dues.advance.flats, t)}
          link={leadsTo(links.advances.to(), 'advances', t)}
        />
      </FigureList>
      <h4 className="text-sm font-medium">{t('dashboard.collections.bands')}</h4>
      <dl className="grid gap-3 sm:grid-cols-4">
        {dues.bands.map((b) => (
          <Figure
            key={b.band}
            testId={`dues-${b.band}`}
            label={t(`dues.bands.${b.band}`)}
            value={formatInr(b.amount)}
            sub={flatsText(b.flats, t)}
            link={leadsTo(links.overdueBand.to(b.band), 'overdueBand', t)}
          />
        ))}
      </dl>
      <p className="text-muted-foreground text-sm">{t('dues.overdueNote')}</p>
      <p className="text-muted-foreground text-sm">{t('dashboard.collections.note')}</p>
    </div>
  );
}
