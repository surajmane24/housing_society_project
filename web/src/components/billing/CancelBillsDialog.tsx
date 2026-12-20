'use client';

import { cancelMonthSchema, cancelReasonSchema } from '@hsp/shared/validation';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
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
 * Cancel one bill (a reason), reverse a payment (the same dialog with `extra`), or every bill of a month (a reason and the month typed as shown, AC-11.1, 11.3). The dialog checks
 * the two fields with the shared schemas, calls `onConfirm(reason)`, and closes only when the call worked; a refusal stays inside.
 */
export function CancelBillsDialog({
  trigger,
  title,
  text,
  confirmLabel,
  typedLabel,
  onConfirm,
  describe,
  extra,
  keepLabel,
}: {
  trigger: ReactNode;
  title: string;
  text: string;
  confirmLabel: string;
  /** For a whole month: what has to be typed ("December 2026"). */
  typedLabel?: string;
  onConfirm: (reason: string) => Promise<unknown>;
  describe: (error: unknown) => string;
  /** More content under the text: the effect of the action, or an extra choice. */
  extra?: ReactNode;
  /** The label of the button that closes the dialog without acting. */
  keepLabel?: string;
}) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState('');
  const [typed, setTyped] = useState('');
  const [errors, setErrors] = useState<{ reason?: string; typed?: string }>({});
  const [failure, setFailure] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);

  const submit = async () => {
    setFailure(null);
    const parsed =
      typedLabel === undefined
        ? cancelReasonSchema.safeParse({ reason })
        : cancelMonthSchema(typedLabel).safeParse({ reason, typed });
    if (!parsed.success) {
      const next: { reason?: string; typed?: string } = {};
      for (const issue of parsed.error.issues) {
        const field = issue.path[0] === 'typed' ? 'typed' : 'reason';
        next[field] = t(issue.message);
      }
      setErrors(next);
      return;
    }
    setErrors({});
    setBusy(true);
    try {
      await onConfirm(parsed.data.reason);
      setOpen(false);
      setReason('');
      setTyped('');
    } catch (error) {
      setFailure(error);
    } finally {
      setBusy(false);
    }
  };

  return (
    <AlertDialog open={open} onOpenChange={setOpen}>
      <AlertDialogTrigger asChild>{trigger}</AlertDialogTrigger>
      <AlertDialogContent>
        <AlertDialogTitle>{title}</AlertDialogTitle>
        <AlertDialogDescription>{text}</AlertDialogDescription>
        {extra}
        <TextField
          id="cancel-reason"
          label={t('billing.bill.reason')}
          value={reason}
          maxLength={200}
          autoComplete="off"
          error={errors.reason}
          onChange={(e) => setReason(e.target.value)}
        />
        {typedLabel !== undefined && (
          <TextField
            id="cancel-typed"
            label={t('billing.bills.typeMonth')}
            value={typed}
            autoComplete="off"
            error={errors.typed}
            onChange={(e) => setTyped(e.target.value)}
          />
        )}
        {failure !== null && <FormAlert>{describe(failure)}</FormAlert>}
        <AlertDialogFooter>
          <AlertDialogCancel>{keepLabel ?? t('billing.bill.keep')}</AlertDialogCancel>
          <Button type="button" disabled={busy} onClick={() => void submit()}>
            {confirmLabel}
          </Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
