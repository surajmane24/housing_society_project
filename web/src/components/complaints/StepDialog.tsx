'use client';

import {
  complaintTextError,
  describeComplaintError,
  isComplaintChanged,
  mustLookAgain,
  useSeenVersion,
  type Seen,
} from '@hsp/shared/api';
import { COMPLAINT_TEXTS, complaintReasonSchema, type ComplaintText } from '@hsp/shared/validation';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { CancelBillsDialog } from '@/components/billing/CancelBillsDialog';
import { Button } from '@/components/ui/button';

/** Why a step was refused, with the status as it is now and "your text is still here" when somebody else was faster (AC-8.7). */
export function StepRefused({
  error,
  number,
  statusText,
  typed = true,
}: {
  error: unknown;
  number: number;
  statusText: string;
  /** The dialog has something the person filled in. */
  typed?: boolean;
}) {
  const { t } = useTranslation();
  return (
    <>
      <p>{describeComplaintError(error, t, number)}</p>
      {isComplaintChanged(error) && (
        <>
          <p>{t('complaints.changedNow', { status: statusText })}</p>
          <p>
            {typed && `${t('complaints.changedKept')} `}
            {t('complaints.changedLook')}
          </p>
        </>
      )}
    </>
  );
}

/**
 * A step on a complaint that takes one text: "not solved", withdraw, resolve, reopen, take away. The button is there while the server allows the step; a
 * dialog that is open stays open with what was typed, also when the step is not possible any more.
 */
export function StepDialog({
  allowed,
  label,
  accessibleLabel,
  primary,
  small,
  title,
  text,
  reasonLabel,
  reasonHint,
  rule,
  initial,
  confirmLabel,
  keepLabel,
  number,
  statusText,
  version,
  onSend,
}: {
  allowed: boolean;
  label: ReactNode;
  accessibleLabel?: string;
  primary?: boolean;
  small?: boolean;
  title: string;
  text: string;
  reasonLabel: string;
  reasonHint?: string;
  rule: ComplaintText;
  /** The text as it is now, when the step changes one. */
  initial?: string;
  confirmLabel: string;
  keepLabel?: string;
  /** The number of the complaint. */
  number: number;
  /** Its status now, as words. */
  statusText: string;
  /** `statusVersion` for the raiser, `stateVersion` for a handler. */
  version: number;
  onSend: (text: string, seen: Seen) => Promise<unknown>;
}) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const { seen, look } = useSeenVersion(version);
  if (!allowed && !open) return null;
  const schema = complaintReasonSchema(rule);
  return (
    <CancelBillsDialog
      trigger={
        <Button
          variant={primary ? 'default' : 'outline'}
          {...(small ? { size: 'sm' as const, className: 'self-start' } : {})}
          {...(accessibleLabel ? { 'aria-label': accessibleLabel } : {})}
        >
          {label}
        </Button>
      }
      title={title}
      text={text}
      confirmLabel={confirmLabel}
      keepLabel={keepLabel ?? t('complaints.answer.goBack')}
      reasonLabel={reasonLabel}
      {...(reasonHint ? { reasonHint } : {})}
      {...(initial ? { initialReason: initial } : {})}
      reasonSchema={schema}
      reasonError={(key) => complaintTextError(rule, key, t)}
      multiline={COMPLAINT_TEXTS[rule].lineBreaks}
      stopAfter={mustLookAgain}
      onOpenChange={setOpen}
      onOpen={look}
      describe={(error) => <StepRefused error={error} number={number} statusText={statusText} />}
      onConfirm={(reason) => onSend(reason, seen)}
    />
  );
}
