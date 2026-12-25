'use client';

import {
  reopenLimitText,
  useRaiserStep,
  type RaiserActions,
  type ResidentComplaint,
  type ResidentEntry,
} from '@hsp/shared/api';
import { complaintStatusText, formatDate, formatDateTime } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { RatingDialog } from './RatingDialog';
import { StepDialog } from './StepDialog';

/** What the steps need of a complaint; both views have it. */
export type RaiserFacts = Pick<
  ResidentComplaint,
  'id' | 'number' | 'status' | 'closedHow' | 'statusVersion' | 'confirmUntil'
> & { timeline: { kind: ResidentEntry['kind'] | string; at: string }[] };

/**
 * What the raiser answers (US-9, US-12): the question while it is Resolved, "Withdraw" before, "Rate" after. The buttons are the `actions` of the server,
 * and every step carries the status version he saw, also when he is a handler himself (design 0.7).
 */
export function RaiserSteps({ complaint: c, actions }: { complaint: RaiserFacts; actions: RaiserActions }) {
  const { t } = useTranslation();
  const step = useRaiserStep(useHspClient(), c.id);
  const resolvedAt = c.timeline.findLast((e) => e.kind === 'RESOLVED')?.at;
  const about = { number: c.number, statusText: complaintStatusText(c, t), version: c.statusVersion };
  return (
    <div className="flex flex-col gap-3 empty:hidden">
      {c.status === 'RESOLVED' && resolvedAt && c.confirmUntil && (
        <p className="font-medium" data-testid="complaint-question">
          {t('complaints.answer.question', { date: formatDate(resolvedAt), until: formatDateTime(c.confirmUntil) })}
        </p>
      )}
      {c.status === 'RESOLVED' && actions.confirm && !actions.notSolved && (
        <p data-testid="reopen-limit">{reopenLimitText(c.number, t)}</p>
      )}
      <div className="flex flex-wrap gap-3 empty:hidden">
        <RatingDialog
          {...about}
          allowed={actions.confirm}
          optional
          primary
          label={t('complaints.answer.yes')}
          title={t('complaints.answer.yesTitle')}
          text={t('complaints.answer.yesText')}
          onSend={(rating, { version, key }) =>
            step.mutateAsync({ step: 'confirm', key, statusVersion: version, ...(rating ? { rating } : {}) })
          }
        />
        <StepDialog
          {...about}
          allowed={actions.notSolved}
          label={t('complaints.answer.no')}
          title={t('complaints.answer.noTitle')}
          text={t('complaints.answer.noText')}
          reasonLabel={t('complaints.answer.reason')}
          rule="notSolvedReason"
          confirmLabel={t('complaints.answer.no')}
          onSend={(reason, { version, key }) =>
            step.mutateAsync({ step: 'notSolved', key, statusVersion: version, reason })
          }
        />
        <StepDialog
          {...about}
          allowed={actions.withdraw}
          label={t('complaints.answer.withdraw')}
          title={t('complaints.answer.withdrawTitle')}
          text={t('complaints.answer.withdrawText')}
          reasonLabel={t('complaints.answer.withdrawReason')}
          rule="withdrawReason"
          confirmLabel={t('complaints.answer.withdraw')}
          onSend={(reason, { version, key }) =>
            step.mutateAsync({ step: 'withdraw', key, statusVersion: version, reason })
          }
        />
        <RatingDialog
          {...about}
          allowed={actions.rate}
          primary
          label={t('complaints.rating.rate')}
          title={t('complaints.rating.rateTitle')}
          text={t('complaints.rating.rateText')}
          onSend={(rating, { key }) => (rating ? step.mutateAsync({ step: 'rate', key, rating }) : Promise.resolve())}
        />
      </div>
    </div>
  );
}
