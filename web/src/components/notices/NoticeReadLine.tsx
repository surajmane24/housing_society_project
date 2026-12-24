'use client';

import { describeNoticeError, useNoticeReadSummary } from '@hsp/shared/api';
import { readLine } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';

/** "Read by 132 of 410 people · 96 of 120 flats" (AC-11.1). Only on pages for a person with `NOTICE_READS_VIEW`, and never for a draft. */
export function NoticeReadLine({ id }: { id: string }) {
  const { t } = useTranslation();
  const summary = useNoticeReadSummary(useHspClient(), id);
  if (!summary.data && !summary.error) return null;
  return (
    <p className="text-sm font-medium" data-testid="read-line">
      {summary.data ? readLine(summary.data, t) : describeNoticeError(summary.error, t)}
    </p>
  );
}
