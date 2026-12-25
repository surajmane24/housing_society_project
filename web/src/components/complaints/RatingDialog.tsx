'use client';

import { complaintTextError, type ComplaintRatingInput } from '@hsp/shared/api';
import { checkRating } from '@hsp/shared/validation';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StarRating } from '@/components/form/StarRating';
import { TextAreaField } from '@/components/form/TextAreaField';
import { ActionDialog, type Seen } from './ActionDialog';

/** Stars and a few words: together with "Yes, it is solved", where they may be left out (AC-9.2), or alone within the 30 days after it (AC-12.3). */
export function RatingDialog({
  optional,
  label,
  onSend,
  ...step
}: {
  allowed: boolean;
  /** The step works without a rating too. */
  optional?: boolean;
  label: string;
  title: string;
  text: string;
  number: number;
  statusText: string;
  version: number;
  onSend: (rating: ComplaintRatingInput | null, seen: Seen) => Promise<unknown>;
}) {
  const { t } = useTranslation();
  const [stars, setStars] = useState(0);
  const [words, setWords] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  return (
    <ActionDialog
      {...step}
      primary
      label={label}
      keepLabel={t('complaints.answer.goBack')}
      buttons={[
        {
          label,
          send: (seen) => {
            const { value, errors: found } = checkRating({ stars, text: words }, Boolean(optional));
            setErrors(found ?? {});
            return found ? null : onSend(value, seen);
          },
        },
      ]}
    >
      <StarRating
        legend={t('complaints.rating.stars')}
        value={stars}
        optional
        error={errors.stars && t(errors.stars)}
        onChange={setStars}
      />
      <TextAreaField
        id="rating-text"
        label={t('complaints.rating.text')}
        value={words}
        error={errors.text && complaintTextError('ratingText', errors.text, t)}
        onChange={(e) => setWords(e.target.value)}
      />
    </ActionDialog>
  );
}
