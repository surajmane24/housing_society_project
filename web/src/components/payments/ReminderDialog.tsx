'use client';

import type { FlatAccount } from '@hsp/shared/api';
import { buildReminderText } from '@hsp/shared/format';
import { LANGUAGES } from '@hsp/shared/i18n';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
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

type Code = 'en' | 'hi' | 'mr';

/**
 * The reminder text of a flat (F-005 US-17): choose the language, read the text, copy it. HSP sends nothing, and the dialog says so
 * (AC-17.2). The text has no resident's name, no number and no link.
 */
export function ReminderDialog({ account, trigger }: { account: FlatAccount; trigger: ReactNode }) {
  const { t, i18n } = useTranslation();
  const [lang, setLang] = useState<Code>(
    i18n.language.slice(0, 2) === 'hi' ? 'hi' : i18n.language.slice(0, 2) === 'mr' ? 'mr' : 'en',
  );
  const [copied, setCopied] = useState(false);
  const text = buildReminderText(i18n.getFixedT(lang), account);

  const copy = async () => {
    await navigator.clipboard.writeText(text);
    setCopied(true);
  };

  return (
    <AlertDialog onOpenChange={() => setCopied(false)}>
      <AlertDialogTrigger asChild>{trigger}</AlertDialogTrigger>
      <AlertDialogContent>
        <AlertDialogTitle>{t('reminder.title', { flat: account.flatLabel })}</AlertDialogTitle>
        <AlertDialogDescription>{t('reminder.notSent')}</AlertDialogDescription>
        <FormField id="reminder-language" label={t('reminder.language')}>
          {(p) => (
            <NativeSelect {...p} value={lang} onChange={(e) => setLang(e.target.value as Code)}>
              {LANGUAGES.map((l) => (
                <option key={l.code} value={l.code}>
                  {l.nativeName}
                </option>
              ))}
            </NativeSelect>
          )}
        </FormField>
        <pre
          data-testid="reminder-text"
          className="bg-muted rounded-md p-3 text-sm whitespace-pre-wrap [overflow-wrap:anywhere]"
          lang={lang}
        >
          {text}
        </pre>
        {copied && (
          <p role="status" className="text-sm">
            {t('reminder.copied')}
          </p>
        )}
        <AlertDialogFooter>
          <AlertDialogCancel>{t('reminder.close')}</AlertDialogCancel>
          <Button onClick={() => void copy()}>{t('reminder.copy')}</Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
