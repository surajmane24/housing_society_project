'use client';

import { useHandlerStep, type HandlerComplaint } from '@hsp/shared/api';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { cn } from '@/lib/utils';
import { EntryForm } from './EntryForm';

type Kind = 'NOTE' | 'REPLY';
const LOOK: Record<Kind, string> = {
  NOTE: 'border-dashed border-amber-600 bg-secondary',
  REPLY: 'border-solid border-primary bg-background',
};

/**
 * Where a handler writes (AC-10.3, AC-10.4). "Internal note" is chosen at the start and again after every text that was sent, so a text typed without
 * a choice never reaches the resident. Who will read it stands in the choice, above the text and on the button.
 */
export function HandlerEntryBox({ complaint: c }: { complaint: Pick<HandlerComplaint, 'id' | 'actions'> }) {
  const { t } = useTranslation();
  const step = useHandlerStep(useHspClient(), c.id);
  const [kind, setKind] = useState<Kind>('NOTE');
  const [sent, setSent] = useState<{ count: number; kind: Kind }>({ count: 0, kind: 'NOTE' });
  const isNote = kind === 'NOTE';
  if (!c.actions.note && !c.actions.reply) return null;

  return (
    <div className={cn('flex flex-col gap-3 rounded-xl border-2 p-4', LOOK[kind])} data-testid="entry-box">
      <EntryForm
        key={sent.count}
        id="entry-text"
        title={t('complaints.entry.title')}
        label={t(isNote ? 'complaints.entry.noteText' : 'complaints.entry.replyText')}
        hint={t(isNote ? 'complaints.entry.noteHint' : 'complaints.entry.replyHint')}
        button={t(isNote ? 'complaints.entry.saveNote' : 'complaints.entry.sendReply')}
        closed={isNote ? !c.actions.note : !c.actions.reply}
        focus={sent.count > 0}
        onSend={async (entry) => {
          await step.mutateAsync({ step: 'entry', kind, ...entry });
          setKind('NOTE');
          setSent(({ count }) => ({ count: count + 1, kind }));
        }}
      >
        <fieldset className="flex flex-col gap-2" disabled={step.isPending}>
          <legend className="mb-1.5 text-sm font-medium">{t('complaints.entry.who')}</legend>
          <div className="grid gap-2 sm:grid-cols-2">
            {(['NOTE', 'REPLY'] as const).map((k) => (
              <label
                key={k}
                className={cn(
                  'flex cursor-pointer gap-2 rounded-md border-2 p-3 text-sm',
                  kind === k ? LOOK[k] : 'bg-background',
                )}
                data-chosen={kind === k}
              >
                <input
                  type="radio"
                  name="entry-kind"
                  className="mt-0.5 size-4 shrink-0"
                  value={k}
                  checked={kind === k}
                  disabled={k === 'REPLY' && !c.actions.reply}
                  aria-describedby={`entry-${k}`}
                  aria-label={t(k === 'NOTE' ? 'complaints.entry.note' : 'complaints.entry.reply')}
                  onChange={() => setKind(k)}
                />
                <span className="flex flex-col gap-1">
                  <span className="font-semibold">
                    {t(k === 'NOTE' ? 'complaints.entry.note' : 'complaints.entry.reply')}
                  </span>
                  <span id={`entry-${k}`}>
                    {k === 'REPLY' && !c.actions.reply
                      ? t('errors.COMPLAINT_CLOSED')
                      : t(k === 'NOTE' ? 'complaints.entry.noteHint' : 'complaints.entry.replyHint')}
                  </span>
                </span>
              </label>
            ))}
          </div>
        </fieldset>
      </EntryForm>
      {sent.count > 0 && (
        <FormAlert tone="info">
          {t(sent.kind === 'NOTE' ? 'complaints.entry.noteSaved' : 'complaints.entry.replySent')}
        </FormAlert>
      )}
    </div>
  );
}
