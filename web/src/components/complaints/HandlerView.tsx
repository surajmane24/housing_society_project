'use client';

import {
  downloadComplaintPhoto,
  useHandlerStep,
  type HandlerComplaint,
  type HandlerEntry,
  type RemovalTarget,
} from '@hsp/shared/api';
import {
  answerTarget,
  complaintAbout,
  complaintStatusText,
  formatDateTime,
  solveTarget,
  targetText,
} from '@hsp/shared/format';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { DetailsList } from '@/components/list/DetailsList';
import { PlainLine } from '@/components/text/PlainText';
import { buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { ActionDialog } from './ActionDialog';
import { CommentBox } from './CommentBox';
import { ComplaintDescription, ComplaintHead, RatingGiven } from './ComplaintParts';
import { ComplaintPhotosList, type PhotoSource } from './ComplaintPhotosList';
import { ComplaintTimeline, type TimelineLine } from './ComplaintTimeline';
import { HandlerEntryBox } from './HandlerEntryBox';
import { HandlerSteps } from './HandlerSteps';
import { RaiserSteps } from './RaiserSteps';
import { Reopened } from './ResidentComplaint';
import { StepDialog } from './StepDialog';

/**
 * S-57 for a handler (AC-6.5): the names, the assignee, the target times, the internal notes and the whole history. When he raised the complaint himself
 * he also answers as the resident, in a part of its own and through the addresses of the raiser (AC-5.9, design 0.7).
 */
export function HandlerView({ complaint: c }: { complaint: HandlerComplaint }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const step = useHandlerStep(client, c.id);
  const about = { number: c.number, statusText: complaintStatusText(c, t), version: c.stateVersion };

  /** AC-11.1, AC-11.2: a text or a photo is taken away for good, with a reason that only the committee sees. */
  const removal = (target: RemovalTarget, what: string, targetId?: string) => (
    <StepDialog
      {...about}
      allowed={c.actions.remove}
      small
      label={t('complaints.handler.remove')}
      accessibleLabel={t('complaints.handler.removeNamed', { what })}
      title={t('complaints.handler.removeTitle', { what })}
      text={t('complaints.handler.removeText')}
      reasonLabel={t('complaints.handler.removeReason')}
      rule="removalReason"
      confirmLabel={t('complaints.handler.remove')}
      keepLabel={t('complaints.handler.keep')}
      onSend={(reason, { key }) =>
        step.mutateAsync({ step: 'remove', key, target, reason, ...(targetId ? { targetId } : {}) })
      }
    />
  );

  const photos: PhotoSource = {
    cacheKey: `handler:${c.id}`,
    load: (photoId) => downloadComplaintPhoto(client, c.id, photoId),
    removeButton: (photo, name) =>
      // AC-11.3: an own photo needs no reason while the complaint is not closed
      photo.mine && c.status !== 'CLOSED' ? (
        <ActionDialog
          {...about}
          allowed={c.actions.remove}
          small
          label={t('complaints.handler.remove')}
          accessibleLabel={t('complaints.handler.removeNamed', { what: name })}
          title={t('complaints.photo.removeTitle')}
          text={t('complaints.photo.removeText')}
          keepLabel={t('complaints.photo.keep')}
          buttons={[
            {
              label: t('complaints.photo.remove'),
              send: ({ key }) => step.mutateAsync({ step: 'remove', key, target: 'PHOTO', targetId: photo.id }),
            },
          ]}
        />
      ) : (
        removal('PHOTO', name, photo.id)
      ),
  };

  const line = (e: HandlerEntry): TimelineLine => {
    const isNote = e.kind === 'NOTE';
    const what = t(`complaints.what.${REMOVABLE[e.kind] ?? 'COMMENT'}`);
    return {
      id: e.id,
      at: e.at,
      by: e.actor?.name ?? t('complaints.by.SYSTEM'),
      what: historyText(e, t),
      internal: isNote,
      facts: facts(e, t),
      text: e.text,
      textRemovedAt: e.textRemovedAt,
      photos: <ComplaintPhotosList photos={e.photos} of={isNote ? 'ofNote' : 'ofComment'} source={photos} />,
      action: e.text && REMOVABLE[e.kind] && removal('ENTRY_TEXT', what, e.id),
    };
  };

  const { raiser } = c;
  const rows = [
    {
      key: 'raiser',
      label: t('complaints.fields.raisedBy'),
      value: (
        <>
          <PlainLine text={raiser.name} />
          {raiser.flats.map((f) => (
            <span key={`${f.label} ${f.relation}`} className="block text-sm font-normal">
              {`${f.label} (${t(`households.relation.${f.relation}`)})`}
            </span>
          ))}
          {raiser.mark !== 'NONE' && (
            <span className="block text-sm font-semibold" data-testid="raiser-mark">
              {t(raiser.mark === 'LEFT_FLAT' ? 'complaints.handler.leftFlat' : 'complaints.handler.leftSociety')}
            </span>
          )}
        </>
      ),
      testId: 'complaint-raiser',
    },
    { key: 'raised', label: t('complaints.fields.raisedAt'), value: formatDateTime(c.raisedAt) },
    { key: 'category', label: t('complaints.fields.category'), value: t(`complaintCategory.${c.category}`) },
    { key: 'about', label: t('complaints.fields.about'), value: complaintAbout(c, t) },
    {
      key: 'assignee',
      label: t('complaints.fields.assignee'),
      value: (
        <>
          <PlainLine
            text={
              c.assignee?.name ??
              (c.wasAssignedTo
                ? t('complaints.handler.unassignedWas', { name: c.wasAssignedTo })
                : t('complaints.handler.unassigned'))
            }
          />
          {c.assignedBy && c.assignedAt && (
            <span className="block text-sm font-normal">
              {`${t('complaints.fields.assigned')}: ${t('complaints.handler.assignedBy', { name: c.assignedBy.name, time: formatDateTime(c.assignedAt) })}`}
            </span>
          )}
        </>
      ),
      testId: 'complaint-assignee',
    },
    {
      key: 'work',
      label: t('complaints.fields.workGivenTo'),
      value: c.workGivenTo ? <PlainLine text={c.workGivenTo} /> : '–',
      testId: 'complaint-work',
    },
    {
      key: 'answer',
      label: t('complaints.fields.answerBy'),
      value: targetText(answerTarget(c), t),
      testId: 'complaint-answer-by',
    },
    {
      key: 'solve',
      label: t('complaints.fields.solveBy'),
      value: targetText(solveTarget(c), t),
      testId: 'complaint-solve-by',
    },
    ...(c.reopenedTimes > 0
      ? [{ key: 'reopened', label: t('complaints.fields.reopened'), value: <Reopened times={c.reopenedTimes} /> }]
      : []),
  ];

  return (
    <article className="flex flex-col gap-6" data-testid="handler-view">
      <ComplaintHead complaint={c} action={c.title && removal('TITLE', t('complaints.what.TITLE'))} />
      {c.isRaiser && c.raiserActions && (
        <Card data-testid="own-complaint">
          <CardContent className="flex flex-col gap-4">
            <h2 className="text-lg font-semibold">{t('complaints.handler.own')}</h2>
            <p className="text-sm">{t('complaints.handler.ownHint')}</p>
            <RaiserSteps complaint={c} actions={c.raiserActions} />
            <CommentBox id={c.id} allowed={c.raiserActions.comment} />
          </CardContent>
        </Card>
      )}
      <Card>
        <CardContent>
          <DetailsList rows={rows} />
        </CardContent>
      </Card>
      <HandlerSteps complaint={c} />
      <ComplaintDescription
        complaint={c}
        action={c.description && removal('DESCRIPTION', t('complaints.what.DESCRIPTION'))}
      >
        <ComplaintPhotosList photos={c.photos} of="ofComplaint" source={photos} />
      </ComplaintDescription>
      {c.rating && (
        <RatingGiven
          rating={c.rating}
          action={c.rating.text && removal('RATING_TEXT', t('complaints.what.RATING_TEXT'))}
        />
      )}
      <ComplaintTimeline lines={c.timeline.map(line)} />
      <HandlerEntryBox complaint={c} />
      <Link href="/complaints" className={buttonVariants({ variant: 'outline', className: 'self-start' })}>
        {t('complaints.backToAll')}
      </Link>
    </article>
  );
}

/** What the text of an entry is called when it is taken away; the kinds the server allows. */
const REMOVABLE: Partial<Record<HandlerEntry['kind'], NonNullable<HandlerEntry['removedKind']>>> = {
  COMMENT: 'COMMENT',
  NOTE: 'NOTE',
  RESOLVED: 'RESOLUTION_NOTE',
  REOPENED_BY_RAISER: 'REASON',
  REOPENED_BY_HANDLER: 'REASON',
  WITHDRAWN: 'REASON',
};

type T = ReturnType<typeof useTranslation>['t'];

function historyText(e: HandlerEntry, t: T): string {
  switch (e.kind) {
    case 'ASSIGNED':
      return t('complaints.history.ASSIGNED', { name: e.assignee?.name ?? '–' });
    case 'CATEGORY_CHANGED':
      return e.oldCategory && e.newCategory
        ? t('complaints.history.categoryFromTo', {
            from: t(`complaintCategory.${e.oldCategory}`),
            to: t(`complaintCategory.${e.newCategory}`),
          })
        : t('complaints.history.CATEGORY_CHANGED');
    case 'TEXT_REMOVED':
      return t('complaints.history.TEXT_REMOVED', {
        what: e.removedKind ? t(`complaints.what.${e.removedKind}`) : '–',
      });
    case 'PHOTOS_EXPIRED':
      return t('complaints.history.PHOTOS_EXPIRED', { photos: e.removedCount ?? 0 });
    default:
      return t(`complaints.history.${e.kind}`);
  }
}

function facts(e: HandlerEntry, t: T): string[] {
  const reopened = e.kind === 'REOPENED_BY_RAISER' || e.kind === 'REOPENED_BY_HANDLER';
  return [
    ...(e.kind === 'RESOLVED' && typeof e.targetMet === 'boolean'
      ? [t(e.targetMet ? 'complaints.history.inTime' : 'complaints.history.late')]
      : []),
    ...(reopened && e.solveBy ? [t('complaints.history.newSolveBy', { time: formatDateTime(e.solveBy) })] : []),
    ...(e.reason ? [t('complaints.history.reason', { reason: e.reason })] : []),
    // a note says so itself
    ...(e.audience === 'HANDLERS' && e.kind !== 'NOTE' ? [t('complaints.handler.onlyCommittee')] : []),
  ];
}
