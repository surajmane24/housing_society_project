'use client';

import type { StatementPreview } from '@hsp/shared/api';
import { formatDateOnly, formatInr } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';

/** Step 3 of S-64: that nothing was lost or misread (AC-3.1, AC-4.1). All figures are the server's. */
export function ReadFigures({ preview }: { preview: StatementPreview }) {
  const { t } = useTranslation();
  const counts = preview.counts;
  if (!counts) return null;
  const withSum = (count: number, sum: string) => t('statements.counts.withSum', { count, sum: formatInr(sum) });
  const rows: [string, string][] = [
    ...(preview.periodFrom && preview.periodTo
      ? [
          [
            t('statements.counts.period'),
            t('statements.period', {
              from: formatDateOnly(preview.periodFrom),
              to: formatDateOnly(preview.periodTo),
            }),
          ] as [string, string],
        ]
      : []),
    [t('statements.counts.rowsRead'), String(counts.rowsRead)],
    [t('statements.counts.moneyIn'), withSum(counts.moneyIn, counts.moneyInSum)],
    [t('statements.counts.moneyOut'), withSum(counts.moneyOut, counts.moneyOutSum)],
    ...counts.skipped.map((s): [string, string] => [
      t('statements.counts.skipped', { reason: t(`statements.problem.${s.reason}`) }),
      t(s.rows > s.firstRowNumbers.length ? 'statements.counts.skippedRowsMore' : 'statements.counts.skippedRows', {
        count: s.rows,
        rows: s.firstRowNumbers.join(', '),
      }),
    ]),
    [t('statements.counts.newLines'), String(counts.newLines)],
  ];
  return (
    <>
      <dl className="text-sm" data-testid="read-figures">
        {rows.map(([label, value]) => (
          <div key={label} className="flex justify-between gap-4 border-b py-1.5">
            <dt>{label}</dt>
            <dd className="text-right font-medium">{value}</dd>
          </div>
        ))}
      </dl>
      {counts.alreadyKnown > 0 && (
        <p className="text-sm">{t('statements.counts.known', { count: counts.alreadyKnown })}</p>
      )}
    </>
  );
}
