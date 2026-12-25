'use client';

import { useComplaintFigures } from '@hsp/shared/api';
import { ratingAverageText } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { cn } from '@/lib/utils';

/** The filter each number stands for: the list then shows exactly that many complaints (AC-6.4). */
const FILTER_OF = {
  open: { status: 'OPEN' },
  inProgress: { status: 'IN_PROGRESS' },
  resolved: { status: 'RESOLVED' },
  pastTarget: { pastTarget: 'true' },
  unassigned: { assigned: 'NONE' },
} as const;
export type FigureFilter = Partial<Record<'status' | 'pastTarget' | 'assigned', string>>;

/** The numbers of the society above the list. A press on one sets its filter and takes every other filter away. */
export function ComplaintFiguresBar({
  isChosen,
  onChoose,
}: {
  isChosen: (filter: FigureFilter) => boolean;
  onChoose: (filter: FigureFilter) => void;
}) {
  const { t } = useTranslation();
  const figures = useComplaintFigures(useHspClient());
  // the list below works without the numbers
  if (figures.isError && !figures.data)
    return <p className="text-muted-foreground text-sm">{t('complaints.figures.loadFailed')}</p>;
  return (
    <section aria-label={t('complaints.figures.title')} className="flex flex-col gap-2">
      <div className="grid grid-cols-2 gap-2 sm:grid-cols-5">
        {(Object.keys(FILTER_OF) as (keyof typeof FILTER_OF)[]).map((name) => {
          const chosen = isChosen(FILTER_OF[name]);
          return (
            <button
              key={name}
              type="button"
              aria-pressed={chosen}
              className={cn(
                'focus-visible:ring-ring flex min-w-0 flex-col items-start gap-1 rounded-md border p-3 text-left outline-none [overflow-wrap:anywhere] focus-visible:ring-2',
                chosen && 'border-primary bg-secondary border-2 underline underline-offset-4',
              )}
              onClick={() => onChoose(FILTER_OF[name])}
            >
              <span className="text-2xl font-semibold" data-testid={`figure-${name}`}>
                {figures.data?.[name] ?? '…'}
              </span>
              <span className="text-sm">{t(`complaints.figures.${name}`)}</span>
            </button>
          );
        })}
      </div>
      {figures.data && (
        <p className="text-sm" data-testid="figure-rating">
          {ratingAverageText(figures.data, t)}
        </p>
      )}
    </section>
  );
}
