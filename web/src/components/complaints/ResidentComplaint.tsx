'use client';

import {
  describeComplaintError,
  describeError,
  downloadMyComplaintPhoto,
  isRefused,
  newRequestKey,
  useMyComplaint,
  useRemoveMyComplaintPhoto,
  type ResidentComplaint as Complaint,
  type ResidentEntry,
} from '@hsp/shared/api';
import { complaintAbout, formatDateTime, residentEntryBy } from '@hsp/shared/format';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { FormAlert } from '@/components/form/FormAlert';
import { DetailsList } from '@/components/list/DetailsList';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { CommentBox } from './CommentBox';
import { ComplaintDescription, ComplaintGone, ComplaintHead, RatingGiven } from './ComplaintParts';
import { ComplaintPhotosList, type PhotoSource } from './ComplaintPhotosList';
import { ComplaintTimeline, type TimelineLine } from './ComplaintTimeline';
import { RaiserSteps } from './RaiserSteps';

/** Loads the own complaint through the address of the raiser. Everything below takes only the resident type, so nothing internal can reach it (AC-4.4). */
export function ResidentComplaint({ id, backTo = '/my-complaints' }: { id: string; backTo?: string }) {
  const { t } = useTranslation();
  const query = useMyComplaint(useHspClient(), id);
  if (query.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  // a refusal wins over what was read before: after a move-out the complaint leaves the page (AC-5.5)
  if (isRefused(query.error)) return <ComplaintGone backTo={backTo} />;
  if (!query.data) return <ComplaintNotLoaded error={query.error} onRetry={() => void query.refetch()} />;
  return <ResidentView complaint={query.data} />;
}

/** The connection or the server failed; it says nothing about whether the complaint exists. */
export function ComplaintNotLoaded({ error, onRetry }: { error: unknown; onRetry: () => void }) {
  const { t } = useTranslation();
  return (
    <section className="flex flex-col items-start gap-3">
      <FormAlert>
        {t('complaints.loadOneFailed')} {describeError(error, t)}
      </FormAlert>
      <Button variant="outline" onClick={onRetry}>
        {t('common.tryAgain')}
      </Button>
    </section>
  );
}

function ResidentView({ complaint: c }: { complaint: Complaint }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const remove = useRemoveMyComplaintPhoto(client, c.id);
  const [key, setKey] = useState('');
  const photos: PhotoSource = {
    cacheKey: `mine:${c.id}`,
    load: (photoId) => downloadMyComplaintPhoto(client, c.id, photoId),
    removeButton: (photo, name) =>
      // AC-11.3: only what he attached himself, and not on a closed complaint; the server checks both again
      photo.mine &&
      c.status !== 'CLOSED' && (
        <ConfirmDialog
          trigger={
            <Button
              variant="outline"
              size="sm"
              disabled={remove.isPending}
              aria-label={`${t('complaints.photo.remove')}: ${name}`}
            >
              {t('complaints.photo.remove')}
            </Button>
          }
          onOpenChange={(open) => open && setKey(newRequestKey())}
          title={t('complaints.photo.removeTitle')}
          description={t('complaints.photo.removeText')}
          confirmLabel={t('complaints.photo.remove')}
          cancelLabel={t('complaints.photo.keep')}
          onConfirm={() => remove.mutate({ photoId: photo.id, key })}
        />
      ),
  };

  const line = (e: ResidentEntry): TimelineLine => ({
    id: e.id,
    at: e.at,
    by: residentEntryBy(e, t),
    what: t(`complaints.history.${e.kind}`),
    text: e.text,
    textRemovedAt: e.textRemovedAt,
    photos: <ComplaintPhotosList photos={e.photos} of="ofComment" source={photos} />,
  });

  return (
    <article className="flex flex-col gap-6" data-testid="resident-view">
      <ComplaintHead complaint={c} />
      <RaiserSteps complaint={c} actions={c.actions} />
      <Card>
        <CardContent>
          <DetailsList
            rows={[
              { key: 'category', label: t('complaints.fields.category'), value: t(`complaintCategory.${c.category}`) },
              { key: 'about', label: t('complaints.fields.about'), value: complaintAbout(c, t) },
              { key: 'raised', label: t('complaints.fields.raisedAt'), value: formatDateTime(c.raisedAt) },
              { key: 'last', label: t('complaints.fields.lastAt'), value: formatDateTime(c.lastUpdateAt) },
              ...(c.reopenedTimes > 0
                ? [
                    {
                      key: 'reopened',
                      label: t('complaints.fields.reopened'),
                      value: <Reopened times={c.reopenedTimes} />,
                    },
                  ]
                : []),
            ]}
          />
        </CardContent>
      </Card>
      {remove.isError && <FormAlert>{describeComplaintError(remove.error, t, c.number)}</FormAlert>}
      <ComplaintDescription complaint={c}>
        <ComplaintPhotosList photos={c.photos} of="ofComplaint" source={photos} />
      </ComplaintDescription>
      {c.rating && <RatingGiven rating={c.rating} />}
      <ComplaintTimeline lines={c.timeline.map(line)} />
      <CommentBox id={c.id} allowed={c.actions.comment} />
      <Link href="/my-complaints" className={buttonVariants({ variant: 'outline', className: 'self-start' })}>
        {t('complaints.backToMine')}
      </Link>
    </article>
  );
}

/** "Reopened 2 times" (AC-9.3). */
export function Reopened({ times }: { times: number }) {
  const { t } = useTranslation();
  return <>{times === 1 ? t('complaints.reopenedOnce') : t('complaints.reopenedTimes', { times })}</>;
}
