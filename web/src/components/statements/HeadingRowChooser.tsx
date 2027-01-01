'use client';

import type { StatementRawRow } from '@hsp/shared/api';
import { useTranslation } from 'react-i18next';
import { PlainLine } from '@/components/text/PlainText';
import { Button } from '@/components/ui/button';

/** HSP found no headings: the first rows of the file as they stand, and a person says which one holds them (AC-2.2). */
export function HeadingRowChooser({
  rows,
  onChoose,
}: {
  rows: StatementRawRow[];
  onChoose: (row: StatementRawRow) => void;
}) {
  const { t } = useTranslation();
  return (
    <>
      <p className="text-sm">{t('statements.upload.chooseRow')}</p>
      <ol className="max-h-96 divide-y overflow-y-auto rounded-md border" data-testid="first-rows">
        {rows.map((row) => (
          <li key={row.rowNumber} className="flex flex-col gap-2 p-3 text-sm sm:flex-row sm:items-center">
            <Button size="sm" variant="outline" className="shrink-0 self-start" onClick={() => onChoose(row)}>
              {t('statements.upload.chooseThisRow', { row: row.rowNumber })}
            </Button>
            <span id={`first-row-${row.rowNumber}`} className="min-w-0">
              <PlainLine text={row.cells.filter((c) => c.trim() !== '').join(' | ')} />
            </span>
          </li>
        ))}
      </ol>
    </>
  );
}
