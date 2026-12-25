'use client';

import {
  complaintTextError,
  isComplaintAlreadySaved,
  isComplaintChanged,
  type ComplaintRatingInput,
} from '@hsp/shared/api';
import { checkRating } from '@hsp/shared/validation';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FormAlert } from '@/components/form/FormAlert';
import { StarRating } from '@/components/form/StarRating';
import { TextAreaField } from '@/components/form/TextAreaField';
import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogTitle,
  AlertDialogTrigger,
} from '@/components/ui/alert-dialog';
import { Button } from '@/components/ui/button';
import { StepRefused, useSeenVersion } from './StepDialog';

/** Stars and a few words: together with "Yes, it is solved", where they may be left out (AC-9.2), or alone within the 30 days after it (AC-12.3). */
export function RatingDialog({
  allowed,
  optional,
  label,
  primary,
  title,
  text,
  number,
  statusText,
  version,
  onSend,
}: {
  allowed: boolean;
  /** The step works without a rating too. */
  optional?: boolean;
  label: string;
  primary?: boolean;
  title: string;
  text: string;
  number: number;
  statusText: string;
  version: number;
  onSend: (rating: ComplaintRatingInput | null, seen: { version: number; key: string }) => Promise<unknown>;
}) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const { seen, look } = useSeenVersion(version);
  const [stars, setStars] = useState(0);
  const [words, setWords] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [failure, setFailure] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);
  if (!allowed && !open) return null;

  const submit = async () => {
    setFailure(null);
    const { value, errors: found } = checkRating({ stars, text: words }, Boolean(optional));
    setErrors(found ?? {});
    if (found) return;
    setBusy(true);
    try {
      await onSend(value, seen);
      setOpen(false);
    } catch (error) {
      setFailure(error);
    } finally {
      setBusy(false);
    }
  };

  return (
    <AlertDialog
      open={open}
      onOpenChange={(next) => {
        setOpen(next);
        if (next) {
          setFailure(null);
          look();
        }
      }}
    >
      <AlertDialogTrigger asChild>
        <Button variant={primary ? 'default' : 'outline'}>{label}</Button>
      </AlertDialogTrigger>
      <AlertDialogContent>
        <AlertDialogTitle>{title}</AlertDialogTitle>
        <AlertDialogDescription>{text}</AlertDialogDescription>
        <StarRating
          legend={t('complaints.rating.stars')}
          value={stars}
          optional
          disabled={busy}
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
        {failure !== null && (
          <FormAlert>
            <StepRefused error={failure} number={number} statusText={statusText} />
          </FormAlert>
        )}
        <AlertDialogFooter>
          <AlertDialogCancel>{t('complaints.answer.goBack')}</AlertDialogCancel>
          <Button
            disabled={busy || isComplaintChanged(failure) || isComplaintAlreadySaved(failure)}
            onClick={() => void submit()}
          >
            {label}
          </Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
