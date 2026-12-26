'use client';

import { cancelReasonSchema, type cancelTypedSchema } from '@hsp/shared/validation';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { FormAlert } from '@/components/form/FormAlert';
import { TextAreaField } from '@/components/form/TextAreaField';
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

/** What a schema of the reason answers; zod schemas of any kind of text fit. */
interface ReasonSchema {
  safeParse: (
    form: unknown,
  ) =>
    | { success: true; data: { reason: string } }
    | { success: false; error: { issues: { path: PropertyKey[]; message: string }[] } };
}

/**
 * Cancel one bill (a reason), reverse a payment (the same dialog with `extra`), or several bills at once: a reason and a text typed as shown, the month of
 * the bills (F-004 AC-11.3) or the number of live bills of a one-time charge (F-006 AC-5.3). The dialog checks the fields with the shared schemas, calls `onConfirm(reason)`, and closes only when the call worked; a refusal stays inside.
 */
export function CancelBillsDialog({
  trigger,
  title,
  text,
  confirmLabel,
  typed: confirmation,
  onConfirm,
  describe,
  extra,
  keepLabel,
  reasonSchema,
  reasonLabel,
  reasonHint,
  initialReason = '',
  reasonError,
  multiline,
  stopAfter,
  onOpenChange,
  onOpen,
}: {
  trigger: ReactNode;
  title: string;
  text: string;
  confirmLabel: string;
  /** For several bills at once: the label of the second field and the schema that knows what has to be typed. */
  typed?: { label: string; schema: ReturnType<typeof cancelTypedSchema> };
  onConfirm: (reason: string) => Promise<unknown>;
  describe: (error: unknown) => ReactNode;
  /** More content under the text: the effect of the action, or an extra choice. */
  extra?: ReactNode;
  /** The label of the button that closes the dialog without acting. */
  keepLabel?: string;
  /** Another rule for the reason, e.g. one that counts characters as the server does. Then the field itself cuts nothing off. */
  reasonSchema?: ReasonSchema;
  /** Another label for the reason. */
  reasonLabel?: string;
  reasonHint?: string;
  /** A text that is there already and is changed here. */
  initialReason?: string;
  /** The text of a message key at the reason, when it names limits; the plain translation when not given. */
  reasonError?: (messageKey: string) => string;
  /** The text may have several lines (F-009, a resolution note). */
  multiline?: boolean;
  /** After such a refusal the person has to look again: the text stays, but the button works only after the dialog was opened anew (F-009 AC-8.7). */
  stopAfter?: (error: unknown) => boolean;
  onOpenChange?: (open: boolean) => void;
  /** The dialog opens now: what the person sees behind it is what he decides on. */
  onOpen?: () => void;
}) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const [written, setReason] = useState<string | null>(null);
  const reason = written ?? initialReason;
  const [typed, setTyped] = useState('');
  const [errors, setErrors] = useState<{ reason?: string; typed?: string }>({});
  const [failure, setFailure] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);

  const submit = async () => {
    setFailure(null);
    const parsed =
      confirmation === undefined
        ? (reasonSchema ?? cancelReasonSchema).safeParse({ reason })
        : confirmation.schema.safeParse({ reason, typed });
    if (!parsed.success) {
      const next: { reason?: string; typed?: string } = {};
      for (const issue of parsed.error.issues) {
        const field = issue.path[0] === 'typed' ? 'typed' : 'reason';
        next[field] = field === 'reason' && reasonError ? reasonError(issue.message) : t(issue.message);
      }
      setErrors(next);
      return;
    }
    setErrors({});
    setBusy(true);
    try {
      await onConfirm(parsed.data.reason);
      setOpen(false);
      onOpenChange?.(false);
      setReason(null);
      setTyped('');
    } catch (error) {
      setFailure(error);
    } finally {
      setBusy(false);
    }
  };

  const reasonField = {
    id: 'cancel-reason',
    label: reasonLabel ?? t('billing.bill.reason'),
    hint: reasonHint,
    value: reason,
    maxLength: reasonSchema ? undefined : 200,
    autoComplete: 'off',
    error: errors.reason,
  };

  return (
    <AlertDialog
      open={open}
      onOpenChange={(next) => {
        setOpen(next);
        onOpenChange?.(next);
        if (next) {
          setFailure(null);
          onOpen?.();
        }
      }}
    >
      <AlertDialogTrigger asChild>{trigger}</AlertDialogTrigger>
      <AlertDialogContent>
        <AlertDialogTitle>{title}</AlertDialogTitle>
        <AlertDialogDescription>{text}</AlertDialogDescription>
        {extra}
        {multiline ? (
          <TextAreaField {...reasonField} rows={5} onChange={(e) => setReason(e.target.value)} />
        ) : (
          <TextField {...reasonField} onChange={(e) => setReason(e.target.value)} />
        )}
        {confirmation !== undefined && (
          <TextField
            id="cancel-typed"
            label={confirmation.label}
            value={typed}
            autoComplete="off"
            error={errors.typed}
            onChange={(e) => setTyped(e.target.value)}
          />
        )}
        {failure !== null && <FormAlert>{describe(failure)}</FormAlert>}
        <AlertDialogFooter>
          <AlertDialogCancel>{keepLabel ?? t('billing.bill.keep')}</AlertDialogCancel>
          <Button
            type="button"
            disabled={busy || (failure !== null && Boolean(stopAfter?.(failure)))}
            onClick={() => void submit()}
          >
            {confirmLabel}
          </Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
