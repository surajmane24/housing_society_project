'use client';

import { useTranslation } from 'react-i18next';
import { Badge } from '@/components/ui/badge';

/** "Done", or "Failed" with the reason and the flat that broke the run (AC-9.6). */
export function BillRunResult({
  run,
}: {
  run: { status?: string | undefined; failureCode?: string | undefined; failureFlatLabel?: string | undefined };
}) {
  const { t } = useTranslation();
  if (run.status !== 'FAILED') return <Badge>{t('billing.runStatus.DONE')}</Badge>;
  return (
    <span className="flex flex-col items-start gap-1">
      <Badge variant="destructive">{t('billing.runStatus.FAILED')}</Badge>
      {run.failureCode && (
        <span className="text-destructive text-sm [overflow-wrap:anywhere]">
          {t(`billing.failure.${run.failureCode}`, { flat: run.failureFlatLabel ?? '', defaultValue: run.failureCode })}
        </span>
      )}
    </span>
  );
}
