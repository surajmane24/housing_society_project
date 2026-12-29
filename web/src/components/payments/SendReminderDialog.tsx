'use client';

import {
  ApiError,
  describeError,
  newRequestKey,
  useFlatReminderPreview,
  useSendFlatReminder,
  type ReminderRecipient,
  type ReminderSent,
  describeFailedRead,
} from '@hsp/shared/api';
import { formatDateTime, formatInr, reminderBlockedText, reminderChannelText } from '@hsp/shared/format';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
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

function Recipient({ r }: { r: ReminderRecipient }) {
  const { t } = useTranslation();
  const channels = [
    reminderChannelText(t, 'inbox', { willSend: r.inApp }),
    reminderChannelText(t, 'push', r.push),
    reminderChannelText(t, 'email', r.email),
  ];
  // T-END (tester 12.5 no. 2): the name and the relation on the first line, the channels on the next one; on wider screens each
  // channel stays in one piece ("e-mail" never breaks at its hyphen), on a phone a long channel text may still wrap
  return (
    <li className="flex flex-col gap-0.5 border-b py-1 last:border-b-0" data-testid="reminder-recipient">
      <span className="flex flex-wrap gap-x-2">
        <span className="font-medium [overflow-wrap:anywhere]">{r.name}</span>
        <span className="text-muted-foreground">{t(`sendReminder.relation.${r.relation}`)}</span>
      </span>
      <span className="text-sm">
        {channels.map((c, i) => (
          <span key={i}>
            {i > 0 && ' · '}
            <span className="sm:whitespace-nowrap">{c}</span>
          </span>
        ))}
      </span>
    </li>
  );
}

/**
 * S-40 (F-010 US-14): sends the dues reminder of one flat through HSP. It shows who gets it on which channels, the English text,
 * the last reminder, and why it cannot be sent (no dues, nobody to notify, reminded in the last 24 hours). A new request key is made
 * every time the dialog opens, so a double click or a retry sends one reminder only.
 */
export function SendReminderDialog({
  flatId,
  flatLabel,
  trigger,
}: {
  flatId: string;
  flatLabel: string;
  trigger: ReactNode;
}) {
  const { t } = useTranslation();
  const client = useHspClient();
  const [open, setOpen] = useState(false);
  const [requestKey, setRequestKey] = useState(newRequestKey);
  const [sent, setSent] = useState<ReminderSent | null>(null);
  const preview = useFlatReminderPreview(client, flatId, open);
  const send = useSendFlatReminder(client);

  const onOpenChange = (next: boolean) => {
    setOpen(next);
    if (next) {
      setRequestKey(newRequestKey());
      setSent(null);
      send.reset();
    }
  };

  const submit = () =>
    send.mutate(
      { flatId, requestKey },
      {
        onSuccess: (r) => setSent(r),
        onError: (e) => {
          // The 24-hour rule or the dues changed since the preview: show the fresh state.
          if (e instanceof ApiError && (e.status === 429 || e.status === 409)) void preview.refetch();
        },
      },
    );

  const p = preview.data;
  const blocked = p ? reminderBlockedText(t, p) : null;
  const sendError =
    send.error instanceof ApiError && (send.error.status === 429 || send.error.status === 409)
      ? null
      : send.error
        ? describeError(send.error, t)
        : null;

  return (
    <AlertDialog open={open} onOpenChange={onOpenChange}>
      <AlertDialogTrigger asChild>{trigger}</AlertDialogTrigger>
      <AlertDialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-xl">
        <AlertDialogTitle>{t('sendReminder.title', { flat: flatLabel })}</AlertDialogTitle>
        {preview.isPending && open && <AlertDialogDescription>{t('common.loading')}</AlertDialogDescription>}
        {preview.isError && <FormAlert>{describeFailedRead(preview.error, t, t('sendReminder.loadFailed'))}</FormAlert>}
        {p && (
          <>
            <AlertDialogDescription data-testid="reminder-figures">
              {t('sendReminder.figures', {
                total: formatInr(p.totalDues ?? '0'),
                overdue: formatInr(p.overdueAmount ?? '0'),
              })}
            </AlertDialogDescription>
            {sent ? (
              <p role="status" data-testid="reminder-sent" className="font-medium">
                {t('sendReminder.sent', { count: sent.recipients })}
              </p>
            ) : (
              <>
                {(p.recipients ?? []).length > 0 && (
                  <div>
                    <p className="text-sm font-medium">{t('sendReminder.willBeSentTo')}</p>
                    <ul data-testid="reminder-recipients" className="text-sm">
                      {(p.recipients ?? []).map((r, i) => (
                        <Recipient key={i} r={r} />
                      ))}
                    </ul>
                  </div>
                )}
                {p.textEn && (
                  <div>
                    <p className="text-sm font-medium">{t('sendReminder.textTitle')}</p>
                    <pre
                      data-testid="reminder-text-en"
                      lang="en"
                      className="bg-muted rounded-md p-3 text-sm whitespace-pre-wrap [overflow-wrap:anywhere]"
                    >
                      {p.textEn}
                    </pre>
                    <p className="text-muted-foreground text-sm">{t('sendReminder.note')}</p>
                  </div>
                )}
                <p className="text-sm" data-testid="reminder-last">
                  {p.lastReminder
                    ? t('sendReminder.last', {
                        at: formatDateTime(p.lastReminder.at),
                        count: p.lastReminder.recipients,
                      })
                    : t('sendReminder.lastNone')}
                </p>
                {blocked && <FormAlert>{blocked}</FormAlert>}
                {sendError && <FormAlert>{sendError}</FormAlert>}
              </>
            )}
          </>
        )}
        <AlertDialogFooter>
          <AlertDialogCancel>{t('sendReminder.cancel')}</AlertDialogCancel>
          {!sent && (
            <Button onClick={submit} disabled={!p?.canSend || send.isPending}>
              {send.isPending ? t('sendReminder.sending') : t('sendReminder.confirm')}
            </Button>
          )}
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
