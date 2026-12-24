'use client';

import type { NoticeStateName } from '@hsp/shared/constants';
import { noticeMarks } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { Badge } from '@/components/ui/badge';

const MARKS = { URGENT: 'destructive', PINNED: 'secondary', NEW: 'default' } as const;
const STATES = { DRAFT: 'outline', PUBLISHED: 'default', EXPIRED: 'secondary', WITHDRAWN: 'secondary' } as const;

/** Urgent, Pinned and New as words (N-7); nothing when the notice has none of them. */
export function NoticeMarks({ notice }: { notice: { urgent: boolean; pinned: boolean; isNew?: boolean } }) {
  const { t } = useTranslation();
  const marks = noticeMarks(notice);
  if (marks.length === 0) return null;
  return (
    <span className="flex flex-wrap gap-1" data-testid="notice-marks">
      {marks.map((m) => (
        <Badge key={m} variant={MARKS[m]}>
          {t(`notices.mark.${m}`)}
        </Badge>
      ))}
    </span>
  );
}

/** Draft, Published, Expired or Withdrawn: for the committee only. */
export function NoticeStateBadge({ state }: { state: NoticeStateName }) {
  const { t } = useTranslation();
  return <Badge variant={STATES[state]}>{t(`noticeState.${state}`)}</Badge>;
}
