'use client';

import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { FormAlert } from '@/components/form/FormAlert';
import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog';
import { Button } from '@/components/ui/button';

/**
 * A small form in a dialog that the screen opens itself: it is there while it is rendered. It stays open until the screen takes it away, so a refusal is
 * shown inside and nothing that was typed is lost. When it closes, the button that opened it has the focus again.
 */
export function FormDialog({
  title,
  text,
  children,
  confirmLabel,
  busy = false,
  blocked = false,
  failure,
  onConfirm,
  onClose,
}: {
  title: string;
  text: string;
  children?: ReactNode;
  confirmLabel: string;
  /** The answer of the server is on its way. */
  busy?: boolean;
  /** The press would be refused for sure, e.g. after "changed by someone else". */
  blocked?: boolean;
  /** Why the last press was refused, as text. */
  failure?: ReactNode;
  onConfirm: () => void;
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const [opener] = useState(() => document.activeElement);
  return (
    <AlertDialog open onOpenChange={(open) => !open && onClose()}>
      <AlertDialogContent
        onCloseAutoFocus={(e) => {
          e.preventDefault();
          if (opener instanceof HTMLElement && opener.isConnected) opener.focus({ preventScroll: true });
        }}
      >
        <AlertDialogTitle>{title}</AlertDialogTitle>
        <AlertDialogDescription>{text}</AlertDialogDescription>
        <form
          noValidate
          className="grid min-w-0 gap-4"
          onSubmit={(e) => {
            e.preventDefault();
            if (!busy && !blocked) onConfirm();
          }}
        >
          {children}
          {failure && <FormAlert>{failure}</FormAlert>}
          <AlertDialogFooter>
            <AlertDialogCancel type="button">{t('common.cancel')}</AlertDialogCancel>
            <Button type="submit" disabled={busy || blocked}>
              {confirmLabel}
            </Button>
          </AlertDialogFooter>
        </form>
      </AlertDialogContent>
    </AlertDialog>
  );
}
