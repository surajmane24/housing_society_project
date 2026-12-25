'use client';

import { useState, type ReactNode } from 'react';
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
import { mustLookAgain, StepRefused, useSeenVersion } from './StepDialog';

export interface Seen {
  version: number;
  key: string;
}

/**
 * A step on a complaint that is not only one text: choices, stars, or only a question. The twin of `StepDialog` with the same rules: there while the
 * server allows the step, open until it worked, and after "changed by someone else" the person looks first.
 */
export function ActionDialog({
  allowed,
  label,
  accessibleLabel,
  primary,
  small,
  title,
  text,
  keepLabel,
  number,
  statusText,
  version,
  children,
  buttons,
  onOpen,
}: {
  allowed: boolean;
  label: string;
  accessibleLabel?: string;
  primary?: boolean;
  small?: boolean;
  title: string;
  text: string;
  keepLabel: string;
  number: number;
  statusText: string;
  version: number;
  /** What the person fills in. Without it the dialog is only a question. */
  children?: ReactNode;
  /** `send` gives null when something has to be corrected first. The last one is the main one. */
  buttons: { label: string; send: (seen: Seen) => Promise<unknown> | null }[];
  onOpen?: () => void;
}) {
  const [open, setOpen] = useState(false);
  const { seen, look } = useSeenVersion(version);
  const [failure, setFailure] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);
  if (!allowed && !open) return null;

  const press = async (send: (seen: Seen) => Promise<unknown> | null) => {
    setFailure(null);
    const sending = send(seen);
    if (!sending) return;
    setBusy(true);
    try {
      await sending;
      setOpen(false);
    } catch (error) {
      setFailure(error);
    } finally {
      setBusy(false);
    }
  };

  return (
    <AlertDialog
      open={open}
      onOpenChange={(next) => {
        setOpen(next);
        if (next) {
          setFailure(null);
          look();
          onOpen?.();
        }
      }}
    >
      <AlertDialogTrigger asChild>
        <Button
          variant={primary ? 'default' : 'outline'}
          {...(small ? { size: 'sm' as const, className: 'self-start' } : {})}
          {...(accessibleLabel ? { 'aria-label': accessibleLabel } : {})}
        >
          {label}
        </Button>
      </AlertDialogTrigger>
      <AlertDialogContent>
        <AlertDialogTitle>{title}</AlertDialogTitle>
        <AlertDialogDescription>{text}</AlertDialogDescription>
        {children}
        {failure !== null && (
          <FormAlert>
            <StepRefused error={failure} number={number} statusText={statusText} typed={Boolean(children)} />
          </FormAlert>
        )}
        <AlertDialogFooter>
          <AlertDialogCancel>{keepLabel}</AlertDialogCancel>
          {buttons.map((b, i) => (
            <Button
              key={b.label}
              variant={i === buttons.length - 1 ? 'default' : 'outline'}
              disabled={busy || mustLookAgain(failure)}
              onClick={() => void press(b.send)}
            >
              {b.label}
            </Button>
          ))}
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
