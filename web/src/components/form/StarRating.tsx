'use client';

import { useTranslation } from 'react-i18next';
import { Button } from '@/components/ui/button';

const STARS = [1, 2, 3, 4, 5];

/** 1 to 5 stars to choose (F-009 US-12): radio buttons, so the arrow keys and a screen reader work, and the choice is also written as words. */
export function StarRating({
  legend,
  value,
  onChange,
  error,
  disabled,
  optional,
}: {
  legend: string;
  /** 0: nothing chosen. */
  value: number;
  onChange: (stars: number) => void;
  error?: string | undefined;
  disabled?: boolean;
  /** The rating may be taken back before it is sent. */
  optional?: boolean;
}) {
  const { t } = useTranslation();
  return (
    <fieldset
      className="flex flex-col gap-1.5"
      disabled={disabled}
      aria-invalid={Boolean(error)}
      aria-describedby={error ? 'stars-error' : undefined}
    >
      <legend className="mb-1.5 text-sm leading-none font-medium">{legend}</legend>
      <div className="flex flex-wrap items-center gap-1">
        {STARS.map((stars) => (
          <label
            key={stars}
            className="has-focus-visible:ring-ring flex size-10 cursor-pointer items-center justify-center rounded-md text-2xl has-focus-visible:ring-2"
          >
            <input
              type="radio"
              name="stars"
              className="sr-only"
              value={stars}
              checked={value === stars}
              aria-label={stars === 1 ? t('complaints.rating.star') : t('complaints.rating.starCount', { stars })}
              onChange={() => onChange(stars)}
            />
            <span aria-hidden="true">{stars <= value ? '★' : '☆'}</span>
          </label>
        ))}
        {optional && value > 0 && (
          <Button type="button" variant="outline" size="sm" onClick={() => onChange(0)}>
            {t('complaints.rating.clear')}
          </Button>
        )}
      </div>
      <p className="text-muted-foreground text-sm" data-testid="stars-chosen">
        {value > 0 ? t('complaints.rating.of', { stars: value }) : t('complaints.rating.clear')}
      </p>
      {error && (
        <p id="stars-error" role="alert" className="text-destructive text-sm">
          {error}
        </p>
      )}
    </fieldset>
  );
}

/** A rating that was given: the stars for the eye, the words for everybody. */
export function Stars({ stars }: { stars: number }) {
  const { t } = useTranslation();
  return (
    <span className="inline-flex flex-wrap items-center gap-x-2">
      <span aria-hidden="true">{'★'.repeat(stars) + '☆'.repeat(5 - stars)}</span>
      <span>{t('complaints.rating.of', { stars })}</span>
    </span>
  );
}
