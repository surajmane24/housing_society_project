'use client';

import {
  ApiError,
  describeNoticeError,
  fieldErrorKeys,
  noticeFieldText,
  noticeHistoryRows,
  useDeleteNotice,
  useMe,
  useNotice,
  useNoticeAction,
  type NoticeDetails,
  type NoticeManageView,
} from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatDateOnly, formatDateTime, todayIst } from '@hsp/shared/format';
import { withdrawReasonSchema } from '@hsp/shared/validation';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { CancelBillsDialog } from '@/components/billing/CancelBillsDialog';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { FormAlert } from '@/components/form/FormAlert';
import { TickField } from '@/components/form/TickField';
import { DetailsList } from '@/components/list/DetailsList';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { NoticeMarks, NoticeStateBadge } from './NoticeBadges';
import { NoticeReadLine } from './NoticeReadLine';
import { NoticeText, NoticeTitle } from './NoticeText';
import { isRefused, NoticeUnavailable } from './NoticeUnavailable';
import { usePublishQuestion } from './usePublishQuestion';

/**
 * S-51: one notice as every reader sees it (F-008 US-9); for a manager also its status, its history and the actions the server allows (AC-7.3).
 * Opening it is the read receipt.
 */
export function NoticeScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const query = useNotice(client, id);
  const society = useMe(client).data?.society.name ?? '';

  if (query.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  // a refusal wins over what was read before: a withdrawn notice leaves the page
  if (!query.data || isRefused(query.error)) return <NoticeUnavailable error={query.error} />;
  const n = query.data;
  const line = [
    t('notices.details.from', { society }),
    n.publishedAt ? formatDateTime(n.publishedAt) : t('notices.list.notPublished'),
    ...(n.updatedAt ? [t('notices.details.updated', { time: formatDateTime(n.updatedAt) })] : []),
  ].join(' · ');

  return (
    <article className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center gap-2">
        <NoticeMarks notice={n} />
        <span className="text-muted-foreground text-sm" data-testid="notice-category">
          {t(`noticeCategory.${n.category}`)}
        </span>
      </div>
      <h1 className="text-2xl font-semibold" data-testid="notice-title">
        <NoticeTitle title={n.title} />
      </h1>
      <p className="text-muted-foreground text-sm" data-testid="notice-line">
        {line}
      </p>
      <Card>
        <CardContent>
          <NoticeText text={n.text} />
        </CardContent>
      </Card>
      <p className="text-muted-foreground text-sm">{t('notices.details.seen')}</p>
      {n.manage && <ManagerPart notice={n} manage={n.manage} />}
      <Link href="/notices" className={buttonVariants({ variant: 'outline', className: 'self-start' })}>
        {t('notices.back')}
      </Link>
    </article>
  );
}

function ManagerPart({ notice, manage }: { notice: NoticeDetails; manage: NoticeManageView }) {
  const { t } = useTranslation();
  const me = useMe(useHspClient()).data;
  // a draft has no read receipts (AC-11.7)
  const seesReads = Boolean(me && hasPermission(me.permissions, 'NOTICE_READS_VIEW')) && manage.state !== 'DRAFT';
  return (
    <Card data-testid="notice-managers">
      <CardContent className="flex flex-col gap-4">
        <h2 className="text-lg font-semibold">{t('notices.details.managers')}</h2>
        <DetailsList
          rows={[
            {
              key: 'state',
              label: t('notices.fields.status'),
              value: <NoticeStateBadge state={manage.state} />,
              testId: 'notice-state',
            },
            {
              key: 'showUntil',
              label: t('notices.fields.showUntil'),
              value: manage.showUntil ? formatDateOnly(manage.showUntil) : '–',
              testId: 'notice-showUntil',
            },
            ...noticeHistoryRows(notice, t).map((r) => ({ ...r, testId: `notice-${r.key}` })),
          ]}
        />
        {seesReads && (
          <div className="flex flex-wrap items-center gap-3">
            <NoticeReadLine id={notice.id} />
            <Link href={`/notices/${notice.id}/reads`} className={buttonVariants({ variant: 'outline', size: 'sm' })}>
              {t('notices.reads.open')}
            </Link>
          </div>
        )}
        <Actions notice={notice} manage={manage} />
      </CardContent>
    </Card>
  );
}

/** AC-5.1 to 5.3, 6.4, 2.6 and "Publish" of a draft. A refusal stays on the page, because the buttons go away with the new status. */
function Actions({ notice, manage }: { notice: NoticeDetails; manage: NoticeManageView }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const act = useNoticeAction(client);
  const remove = useDeleteNotice(client);
  const [urgent, setUrgent] = useState(false);
  /** The version behind the open question: a newer one that is read meanwhile is never published, withdrawn or deleted unseen. */
  const [seen, setSeen] = useState(0);
  const { id } = notice;
  const allowed = manage.actions;
  const busy = act.isPending || remove.isPending || remove.isSuccess;
  const question = usePublishQuestion((asUrgent) =>
    act.mutate({ id, action: 'publish', version: seen, urgent: asUrgent }),
  );
  const start = () => {
    act.reset();
    remove.reset();
    question.forgetProblem();
    setSeen(manage.version);
  };
  const pin = (action: 'pin' | 'unpin') => {
    start();
    act.mutate({ id, action, version: manage.version });
  };

  const conflict = act.error instanceof ApiError && act.error.status === 409;
  // the dialog of "Withdraw" shows its other failures itself
  const failure = remove.error ?? (act.variables?.action !== 'withdraw' || conflict ? act.error : null);
  const fields = Object.entries(fieldErrorKeys(failure));

  return (
    <>
      {(failure || question.problem) && (
        <FormAlert>
          <div data-testid="notice-failure">
            {question.problem ??
              (fields.length > 0
                ? fields.map(([field, key]) => (
                    <p
                      key={field}
                    >{`${t(`notices.fields.${field}`)}: ${noticeFieldText(field, key, t, todayIst())}`}</p>
                  ))
                : describeNoticeError(failure, t))}
          </div>
        </FormAlert>
      )}
      {allowed.publish && (
        <TickField
          id="notice-urgent"
          label={t('notices.publish.urgent')}
          checked={urgent}
          disabled={busy}
          onChange={setUrgent}
        />
      )}
      <div className="flex flex-wrap gap-3">
        {allowed.publish && (
          <Button
            disabled={busy || question.isAsking}
            onClick={() => {
              start();
              void question.ask(urgent);
            }}
          >
            {t('notices.action.publish')}
          </Button>
        )}
        {allowed.change && (
          <Link href={`/notices/${id}/edit`} className={buttonVariants({ variant: 'outline' })}>
            {t('notices.action.change')}
          </Link>
        )}
        {allowed.pin && (
          <Button variant="outline" disabled={busy} onClick={() => pin('pin')}>
            {t('notices.action.pin')}
          </Button>
        )}
        {allowed.unpin && (
          <Button variant="outline" disabled={busy} onClick={() => pin('unpin')}>
            {t('notices.action.unpin')}
          </Button>
        )}
        {allowed.withdraw && (
          <CancelBillsDialog
            trigger={
              <Button variant="outline" disabled={busy}>
                {t('notices.action.withdraw')}
              </Button>
            }
            title={t('notices.action.withdrawTitle')}
            text={t('notices.action.withdrawText')}
            confirmLabel={t('notices.action.withdraw')}
            keepLabel={t('notices.action.goBack')}
            reasonLabel={t('notices.action.reason')}
            reasonSchema={withdrawReasonSchema}
            describe={(error) => describeNoticeError(error, t)}
            onOpen={start}
            onConfirm={async (reason) => {
              try {
                await act.mutateAsync({ id, action: 'withdraw', version: seen, reason });
              } catch (error) {
                // the notice has to be looked at again: the dialog closes and the page says why
                if (!(error instanceof ApiError && error.status === 409)) throw error;
              }
            }}
          />
        )}
        {allowed.delete && (
          <ConfirmDialog
            trigger={
              <Button variant="outline" disabled={busy}>
                {t('notices.action.delete')}
              </Button>
            }
            onOpenChange={(open) => open && start()}
            title={t('notices.action.deleteTitle')}
            description={t('notices.action.deleteText')}
            confirmLabel={t('notices.action.delete')}
            cancelLabel={t('notices.action.goBack')}
            onConfirm={() => remove.mutate({ id, version: seen }, { onSuccess: () => router.push('/notices/all') })}
          />
        )}
      </div>
      {question.dialog}
    </>
  );
}
