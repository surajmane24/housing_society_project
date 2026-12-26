import { useState } from 'react';
import {
  checkComplaint,
  checkComplaintText,
  type ComplaintFormValues,
  type ComplaintText,
} from '../../validation/complaints';
import type { HspClient } from '../client';
import {
  isComplaintAlreadySaved,
  isComplaintChanged,
  type ComplaintInput,
  type ResidentComplaint,
} from '../complaints';
import { fieldErrorKeys } from '../errors';
import { newRequestKey } from '../requestKey';
import { useRaiseComplaint } from './complaints';

/** What the forms about a complaint do on the web and on the phone; the screens only draw it. */

/** The photos of a form: `useFileUploads` on the web, `usePhotoUploads` on the phone. */
export interface FormPhotos {
  busy: boolean;
  fileIds: string[];
  /** May the form be sent with exactly the photos of the list? */
  confirmSave: () => boolean;
}

/** After these the same press would be refused again: the person has to look at the complaint first. */
export const mustLookAgain = (error: unknown): boolean => isComplaintChanged(error) || isComplaintAlreadySaved(error);

/** What a step was opened with. */
export interface Seen {
  /** `statusVersion` for the raiser, `stateVersion` for a handler (design 0.7). */
  version: number;
  key: string;
}

/**
 * The version the person saw and one request key for every try, so nothing is done to a complaint that he has not seen and a second press does nothing
 * twice (AC-8.7, AC-8.9). Taken again each time the question is opened (`look`).
 */
export function useSeenVersion(version: number) {
  const [seen, setSeen] = useState<Seen>({ version, key: '' });
  return { seen, look: () => setSeen({ version, key: newRequestKey() }) };
}

/** A step on a complaint with a question before it: open until it worked, and after "changed by someone else" the person looks first. */
export function useComplaintStep(version: number) {
  const { seen, look } = useSeenVersion(version);
  const [open, setOpen] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);
  return {
    open,
    failure,
    busy,
    /** Pressing again is useless until the question is opened again. */
    blocked: busy || mustLookAgain(failure),
    start: () => {
      setFailure(null);
      look();
      setOpen(true);
    },
    close: () => setOpen(false),
    /** `send` gives null when something has to be corrected first. */
    press: async (send: (seen: Seen) => Promise<unknown> | null) => {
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
    },
  };
}

/** A text with photos under a complaint: a comment, an internal note or a reply. After a refusal text and photos stay. */
export function useComplaintEntry(
  photos: FormPhotos,
  onSend: (entry: { key: string; text: string; photoIds: string[] }) => Promise<unknown>,
) {
  const rule: ComplaintText = 'comment';
  const [key, setKey] = useState(newRequestKey);
  const [text, setText] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [failure, setFailure] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);
  const fields = fieldErrorKeys(failure);

  const send = async () => {
    const photosReady = photos.confirmSave();
    const { value, error } = checkComplaintText(rule, text);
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

  return {
    text,
    setText: (typed: string) => {
      setText(typed);
      setProblem(null);
    },
    /** The message keys of what is wrong with the text and with the photos. */
    textKey: problem ?? fields.text,
    photosKey: fields.photoIds,
    /** Only when it is not told at a field. */
    failure: Object.keys(fields).length === 0 ? failure : null,
    busy,
    send,
  };
}

const EMPTY: ComplaintFormValues = { category: '', about: '', flatId: '', place: '', title: '', description: '' };

/** The form of a complaint (US-2). One request key per opened form, kept for every try, so a double press or a lost answer never makes a second one (AC-2.6). */
export function useComplaintForm(
  client: HspClient,
  flats: { flatId: string }[],
  photos: FormPhotos,
  onRaised: (complaint: ResidentComplaint) => void,
) {
  const raise = useRaiseComplaint(client);
  const [key, setKey] = useState(newRequestKey);
  // with one flat it is already chosen (AC-2.3)
  const [form, setForm] = useState({ ...EMPTY, flatId: flats.length === 1 ? flats[0]!.flatId : '' });
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [failure, setFailure] = useState<unknown>(null);

  const forget = (...fields: string[]) =>
    setErrors((e) => Object.fromEntries(Object.entries(e).filter(([name]) => !fields.includes(name))));

  const send = async () => {
    const photosReady = photos.confirmSave();
    // what does not belong to "About" is not sent, but stays in the form
    const { value, errors: found } = checkComplaint({
      ...form,
      ...(form.about === 'FLAT' ? { place: '' } : { flatId: '' }),
    });
    setErrors(found);
    setFailure(null);
    if (!value || !photosReady) return;
    try {
      onRaised(await raise.mutateAsync({ key, form: { ...value, photoIds: photos.fileIds } as ComplaintInput }));
    } catch (error) {
      setErrors(fieldErrorKeys(error));
      setFailure(error);
      if (isComplaintAlreadySaved(error)) setKey(newRequestKey());
    }
  };

  return {
    form,
    set: (field: keyof ComplaintFormValues, value: string) => {
      setForm((f) => ({ ...f, [field]: value }));
      if (field === 'about') forget('about', 'flatId', 'place');
      else forget(field);
    },
    /** The message key at each wrong field. */
    errors,
    forget,
    failure,
    /** Also after success: the next page is on its way. */
    locked: raise.isPending || raise.isSuccess,
    send,
  };
}
