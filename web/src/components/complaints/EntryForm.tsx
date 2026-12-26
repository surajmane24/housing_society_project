'use client';

import { complaintTextError, describeComplaintError, useComplaintEntry } from '@hsp/shared/api';
import { COMMENT_PHOTO_LIMITS } from '@hsp/shared/validation';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { FormAlert } from '@/components/form/FormAlert';
import { TextAreaField } from '@/components/form/TextAreaField';
import { Button } from '@/components/ui/button';
import { PhotoUpload, useComplaintPhotos } from './PhotoUpload';

/**
 * A text with up to two photos under a complaint: the comment of the raiser and, with a choice above it, the note or the reply of a handler. After a
 * refusal text and photos stay, also when the complaint was closed meanwhile (`closed`). The parent makes a new form (`key`) after it was sent.
 */
export function EntryForm({
  id,
  title,
  children,
  label,
  hint,
  button,
  closed,
  focus,
  onSend,
}: {
  id: string;
  title: string;
  /** Above the text: who will read it. */
  children?: ReactNode;
  label: string;
  hint: string;
  button: string;
  /** The text cannot be sent now; it stays readable. A form in which nothing was done is not shown then. */
  closed: boolean;
  /** The form before this one was sent: the keyboard goes on where it was. */
  focus: boolean;
  onSend: (entry: { key: string; text: string; photoIds: string[] }) => Promise<unknown>;
}) {
  const { t } = useTranslation();
  const photos = useComplaintPhotos(COMMENT_PHOTO_LIMITS);
  const { text, textKey, photosKey, failure, busy, ...entry } = useComplaintEntry(photos, onSend);
  if (closed && !children && text === '' && photos.items.length === 0) return null;

  return (
    <form
      className="flex flex-col gap-4"
      noValidate
      onSubmit={(e) => {
        e.preventDefault();
        if (!busy && !photos.busy && !closed) void entry.send();
      }}
    >
      <h2 className="text-lg font-semibold">{title}</h2>
      {children}
      <TextAreaField
        id={id}
        label={label}
        hint={hint}
        rows={4}
        autoFocus={focus}
        value={text}
        disabled={busy}
        error={textKey && complaintTextError('comment', textKey, t)}
        onChange={(e) => entry.setText(e.target.value)}
      />
      <PhotoUpload
        photos={photos}
        disabled={busy}
        error={photosKey && t(photosKey, { defaultValue: t('validation.invalid') })}
      />
      {closed && <FormAlert>{t('errors.COMPLAINT_CLOSED')}</FormAlert>}
      {failure !== null && !closed && <FormAlert>{describeComplaintError(failure, t)}</FormAlert>}
      <Button type="submit" className="self-start" disabled={busy || photos.busy || closed}>
        {button}
      </Button>
    </form>
  );
}
