'use client';

import {
  describeError,
  newRequestKey,
  useBulkReminderPreview,
  useSendBulkReminders,
  type BulkReminderResult,
  type ReminderFilters,
} from '@hsp/shared/api';
import { useRef, useState, type ReactNode } from 'react';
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

/**
 * S-41 (F-010 US-15): "Send reminders" on the dues list. It counts the flats of the list (with its filters), the ones skipped and
 * why, and the people; then it reminds them in one go and lists the flats it skipped. More than 500 flats: TOO_MANY_FLATS, the
 * screen asks to narrow the list. A new request key on every open keeps a retry to one reminder per flat; a double click sends one request, because a
 * second one would be answered REMINDERS_BUSY and hide the result of the first (B-004).
 */
export function BulkReminderDialog({ filters, trigger }: { filters: ReminderFilters; trigger: ReactNode }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const [open, setOpen] = useState(false);
  const [requestKey, setRequestKey] = useState(newRequestKey);
  const [result, setResult] = useState<BulkReminderResult | null>(null);
  const preview = useBulkReminderPreview(client, filters, open);
  const send = useSendBulkReminders(client);
  const sending = useRef(false); // the button is switched off a moment after the click only

  const onOpenChange = (next: boolean) => {
    setOpen(next);
    sending.current = false;
    if (next) {
      setRequestKey(newRequestKey());
      setResult(null);
      send.reset();
    }
  };

  const sendOnce = () => {
    if (sending.current) return;
    sending.current = true;
    send.mutate(
      { filters, requestKey },
      { onSuccess: (r) => setResult(r), onSettled: () => (sending.current = false) },
    );
  };

  const p = preview.data;
  const canSend = Boolean(p && (p.flatsToRemind ?? 0) > 0) && !send.isPending;

  return (
    <AlertDialog open={open} onOpenChange={onOpenChange}>
      <AlertDialogTrigger asChild>{trigger}</AlertDialogTrigger>
      <AlertDialogContent className="max-h-[90vh] overflow-y-auto">
        <AlertDialogTitle>{t('sendReminder.bulk.title')}</AlertDialogTitle>
        {preview.isPending && open && <AlertDialogDescription>{t('common.loading')}</AlertDialogDescription>}
        {preview.isError && <FormAlert>{describeError(preview.error, t)}</FormAlert>}
        {p && !result && (
          <>
            <AlertDialogDescription asChild>
              <ul data-testid="bulk-reminder-counts" className="text-sm">
                <li>{t('sendReminder.bulk.flatsInList', { count: p.flatsInList ?? 0 })}</li>
                <li className="font-medium">{t('sendReminder.bulk.toRemind', { count: p.flatsToRemind ?? 0 })}</li>
                <li>{t('sendReminder.bulk.skippedRecently', { count: p.skipped?.remindedRecently ?? 0 })}</li>
                <li>{t('sendReminder.bulk.skippedNobody', { count: p.skipped?.nobodyToNotify ?? 0 })}</li>
                <li>{t('sendReminder.bulk.people', { count: p.people ?? 0 })}</li>
              </ul>
            </AlertDialogDescription>
            <p className="text-muted-foreground text-sm">{t('sendReminder.note')}</p>
            {(p.flatsToRemind ?? 0) === 0 && <FormAlert tone="info">{t('sendReminder.bulk.nothing')}</FormAlert>}
          </>
        )}
        {send.error && <FormAlert>{describeError(send.error, t)}</FormAlert>}
        {result && (
          <div role="status" data-testid="bulk-reminder-result" className="flex flex-col gap-2 text-sm">
            <p className="font-medium">{t('sendReminder.bulk.reminded', { count: result.flatsReminded ?? 0 })}</p>
            <p>{t('sendReminder.bulk.people', { count: result.people ?? 0 })}</p>
            {(result.skipped ?? []).length > 0 && (
              <>
                <p>{t('sendReminder.bulk.skipped', { count: (result.skipped ?? []).length })}</p>
                <ul data-testid="bulk-reminder-skipped" className="max-h-60 overflow-y-auto">
                  {(result.skipped ?? []).map((s) => (
                    <li key={s.flatId}>
                      {s.flatLabel} — {t(`sendReminder.bulk.reason.${s.reason}`)}
                    </li>
                  ))}
                </ul>
              </>
            )}
          </div>
        )}
        <AlertDialogFooter>
          <AlertDialogCancel>{t('sendReminder.cancel')}</AlertDialogCancel>
          {!result && (
            <Button disabled={!canSend} onClick={sendOnce}>
              {send.isPending ? t('sendReminder.sending') : t('sendReminder.bulk.confirm')}
            </Button>
          )}
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
