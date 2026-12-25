'use client';

import {
  complaintTextError,
  describeComplaintError,
  fieldErrorKeys,
  isComplaintAlreadySaved,
  newRequestKey,
} from '@hsp/shared/api';
import { checkComplaintText, COMMENT_PHOTO_LIMITS } from '@hsp/shared/validation';
import { useState, type ReactNode } from 'react';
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
  const [key, setKey] = useState(newRequestKey);
  const [text, setText] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [failure, setFailure] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);
  const photos = useComplaintPhotos(COMMENT_PHOTO_LIMITS);
  const fields = fieldErrorKeys(failure);
  const textKey = problem ?? fields.text;

  if (closed && !children && text === '' && photos.items.length === 0) return null;

  const send = async () => {
    const photosReady = photos.confirmSave();
    const { value, error } = checkComplaintText('comment', text);
    setProblem(error);
    setFailure(null);
    if (value === null || !photosReady) return;
    setBusy(true);
    try {
      await onSend({ key, text: value, photoIds: photos.fileIds });
    } catch (refused) {
      setFailure(refused);
      // the first try was saved with another text after all: this text is a new one
      if (isComplaintAlreadySaved(refused)) setKey(newRequestKey());
      setBusy(false);
    }
  };

  return (
    <form
      className="flex flex-col gap-4"
      noValidate
      onSubmit={(e) => {
        e.preventDefault();
        if (!busy && !photos.busy && !closed) void send();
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
        onChange={(e) => {
          setText(e.target.value);
          setProblem(null);
        }}
      />
      <PhotoUpload
        photos={photos}
        disabled={busy}
        error={fields.photoIds && t(fields.photoIds, { defaultValue: t('validation.invalid') })}
      />
      {closed && <FormAlert>{t('errors.COMPLAINT_CLOSED')}</FormAlert>}
      {failure !== null && !closed && Object.keys(fields).length === 0 && (
        <FormAlert>{describeComplaintError(failure, t)}</FormAlert>
      )}
      <Button type="submit" className="self-start" disabled={busy || photos.busy || closed}>
        {button}
      </Button>
    </form>
  );
}
