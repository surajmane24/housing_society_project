import {
  complaintTextError,
  reopenLimitText,
  useRaiserStep,
  type ComplaintRatingInput,
  type RaiserActions,
  type ResidentComplaint,
  type Seen,
} from '@hsp/shared/api';
import { complaintStatusText, formatDate, formatDateTime } from '@hsp/shared/format';
import { checkRating } from '@hsp/shared/validation';
import { useState, type ComponentProps } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { StarRating } from '@/components/form/StarRating';
import { TextField } from '@/components/form/TextField';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';
import { StepPanel, TextStep } from './StepPanel';

/** What the steps need of a complaint; both views have it. */
type RaiserFacts = Pick<
  ResidentComplaint,
  'id' | 'number' | 'status' | 'closedHow' | 'statusVersion' | 'confirmUntil'
> & { timeline: { kind: string; at: string }[] };

/**
 * What the raiser answers (US-9, US-12): the question while it is Resolved, "Withdraw" before, "Rate" after. The buttons are the `actions` of the server,
 * and every step carries the status version he saw, also when he is a handler himself (design 0.7).
 */
export function RaiserSteps({ complaint: c, actions }: { complaint: RaiserFacts; actions: RaiserActions }) {
  const { t } = useTranslation();
  const step = useRaiserStep(useHspClient(), c.id);
  const resolvedAt = c.timeline.filter((e) => e.kind === 'RESOLVED').at(-1)?.at;
  const about = { number: c.number, statusText: complaintStatusText(c, t), version: c.statusVersion };
  return (
    <>
      {c.status === 'RESOLVED' && resolvedAt && c.confirmUntil ? (
        <Text style={styles.question} testID="complaint-question">
          {t('complaints.answer.question', { date: formatDate(resolvedAt), until: formatDateTime(c.confirmUntil) })}
        </Text>
      ) : null}
      {c.status === 'RESOLVED' && actions.confirm && !actions.notSolved ? (
        <Text style={styles.text} testID="reopen-limit">
          {reopenLimitText(c.number, t)}
        </Text>
      ) : null}
      <RatingStep
        {...about}
        testID="step-confirm"
        allowed={actions.confirm}
        primary
        optional
        label={t('complaints.answer.yes')}
        title={t('complaints.answer.yesTitle')}
        text={t('complaints.answer.yesText')}
        onSend={(rating, { version, key }) =>
          step.mutateAsync({ step: 'confirm', key, statusVersion: version, ...(rating ? { rating } : {}) })
        }
      />
      <TextStep
        {...about}
        testID="step-not-solved"
        allowed={actions.notSolved}
        label={t('complaints.answer.no')}
        title={t('complaints.answer.noTitle')}
        text={t('complaints.answer.noText')}
        reasonLabel={t('complaints.answer.reason')}
        rule="notSolvedReason"
        onSend={(reason, { version, key }) =>
          step.mutateAsync({ step: 'notSolved', key, statusVersion: version, reason })
        }
      />
      <TextStep
        {...about}
        testID="step-withdraw"
        allowed={actions.withdraw}
        label={t('complaints.answer.withdraw')}
        title={t('complaints.answer.withdrawTitle')}
        text={t('complaints.answer.withdrawText')}
        reasonLabel={t('complaints.answer.withdrawReason')}
        rule="withdrawReason"
        onSend={(reason, { version, key }) =>
          step.mutateAsync({ step: 'withdraw', key, statusVersion: version, reason })
        }
      />
      <RatingStep
        {...about}
        testID="step-rate"
        allowed={actions.rate}
        primary
        label={t('complaints.rating.rate')}
        title={t('complaints.rating.rateTitle')}
        text={t('complaints.rating.rateText')}
        onSend={(rating, { key }) => (rating ? step.mutateAsync({ step: 'rate', key, rating }) : Promise.resolve())}
      />
    </>
  );
}

/** Stars and a few words: together with "Yes, it is solved", where they may be left out (AC-9.2), or alone within the 30 days after it (AC-12.3). */
function RatingStep({
  optional = false,
  onSend,
  ...step
}: Omit<ComponentProps<typeof StepPanel>, 'send'> & {
  optional?: boolean;
  onSend: (rating: ComplaintRatingInput | null, seen: Seen) => Promise<unknown>;
}) {
  const { t } = useTranslation();
  const [stars, setStars] = useState(0);
  const [words, setWords] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  return (
    <StepPanel
      {...step}
      send={(seen) => {
        const { value, errors: found } = checkRating({ stars, text: words }, optional);
        setErrors(found ?? {});
        return found ? null : onSend(value, seen);
      }}
    >
      <StarRating
        label={t('complaints.rating.stars')}
        value={stars}
        error={errors.stars ? t(errors.stars) : undefined}
        onChange={setStars}
      />
      <TextField
        testID="rating-text"
        label={t('complaints.rating.text')}
        multiline
        value={words}
        error={errors.text ? complaintTextError('ratingText', errors.text, t) : undefined}
        onChangeText={setWords}
      />
    </StepPanel>
  );
}

const styles = StyleSheet.create({
  question: { fontSize: 16, fontWeight: '500', color: colors.text },
  text: { fontSize: 14, color: colors.text },
});
