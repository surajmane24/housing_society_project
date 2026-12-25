'use client';

import type { ComplaintRating, ResidentComplaint } from '@hsp/shared/api';
import { complaintNumber, complaintStatusText, formatDateTime, removedText } from '@hsp/shared/format';
import Link from 'next/link';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Stars } from '@/components/form/StarRating';
import { PlainLine, PlainText } from '@/components/text/PlainText';
import { buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/** What both views show the same way. It takes only fields that the raiser may see. */
export type SharedFacts = Pick<
  ResidentComplaint,
  'number' | 'title' | 'titleRemovedAt' | 'description' | 'descriptionRemovedAt' | 'status' | 'closedHow'
>;

/** Number and title as the heading of the page, and the status as words, read out when it changes. */
export function ComplaintHead({ complaint: c, action }: { complaint: SharedFacts; action?: ReactNode }) {
  const { t } = useTranslation();
  return (
    <div className="flex flex-col items-start gap-2">
      <p
        role="status"
        className="bg-secondary text-secondary-foreground rounded-md px-2 py-1 text-sm font-medium"
        data-testid="complaint-status"
      >
        {complaintStatusText(c, t)}
      </p>
      <h1 className="text-2xl font-semibold [overflow-wrap:anywhere]" data-testid="complaint-title">
        {complaintNumber(c.number)}{' '}
        {c.titleRemovedAt ? (
          <span className="text-muted-foreground font-normal italic">{removedText(c.titleRemovedAt, t)}</span>
        ) : (
          <PlainLine text={c.title ?? ''} />
        )}
      </h1>
      {action}
    </div>
  );
}

/** The description with its line breaks, and under it the photos. */
export function ComplaintDescription({
  complaint: c,
  action,
  children,
}: {
  complaint: SharedFacts;
  action?: ReactNode;
  children?: ReactNode;
}) {
  const { t } = useTranslation();
  return (
    <Card>
      <CardContent className="flex flex-col gap-4">
        <h2 className="text-lg font-semibold">{t('complaints.fields.description')}</h2>
        {c.descriptionRemovedAt ? (
          <p className="text-muted-foreground italic">{removedText(c.descriptionRemovedAt, t)}</p>
        ) : (
          <PlainText text={c.description ?? ''} testId="complaint-description" />
        )}
        {action}
        {children}
      </CardContent>
    </Card>
  );
}

/** The rating the raiser gave (AC-12.1); a handler sees the same with "Remove" at the text. */
export function RatingGiven({ rating, action }: { rating: ComplaintRating; action?: ReactNode }) {
  const { t } = useTranslation();
  return (
    <Card data-testid="complaint-rating">
      <CardContent className="flex flex-col gap-2">
        <h2 className="text-lg font-semibold">{t('complaints.fields.rating')}</h2>
        <Stars stars={rating.stars} />
        <p className="text-muted-foreground text-sm">{formatDateTime(rating.ratedAt)}</p>
        {rating.textRemovedAt ? (
          <p className="text-muted-foreground italic">{removedText(rating.textRemovedAt, t)}</p>
        ) : (
          rating.text && <PlainText text={rating.text} />
        )}
        {action}
      </CardContent>
    </Card>
  );
}

/** Instead of a complaint the person may not see, whatever the reason is (AC-5.12). */
export function ComplaintGone({ backTo }: { backTo: string | null }) {
  const { t } = useTranslation();
  return (
    <section className="flex flex-col items-start gap-4">
      <h1 className="text-2xl font-semibold" data-testid="complaint-gone">
        {t('complaints.notAvailable')}
      </h1>
      {backTo && (
        <Link href={backTo} className={buttonVariants({ variant: 'outline' })}>
          {t(backTo === '/complaints' ? 'complaints.backToAll' : 'complaints.backToMine')}
        </Link>
      )}
    </section>
  );
}

/** AC-2.8: a person whom the committee has not linked to a flat yet. Not an error. */
export function ComplaintsNotLinked() {
  const { t } = useTranslation();
  return (
    <section className="flex flex-col gap-4" data-testid="complaints-not-linked">
      <h1 className="text-2xl font-semibold">{t('complaints.title')}</h1>
      <p>{t('errors.COMPLAINTS_NOT_LINKED')}</p>
    </section>
  );
}
