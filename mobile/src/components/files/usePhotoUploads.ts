import { ApiError, type PhoneFile } from '@hsp/shared/api';
import type { FileKindName } from '@hsp/shared/format';
import type { FileLimits } from '@hsp/shared/validation';
import { useEffect, useRef, useState } from 'react';
import { forgetPhoto, photoFile } from '@/lib/photoCache';
import { pickPhoto, type PhotoSource } from '@/lib/pickPhoto';
import { shrinkPhoto } from '@/lib/shrinkPhoto';

export interface PhotoItem {
  /** Names the item in the list of the screen; not the id of the file. */
  key: string;
  /** Where "Try again" takes a new one from, when the photo itself could not be used. */
  source: PhotoSource;
  /** The id of the stored file, once it is uploaded. */
  id?: string;
  /** A small picture as a `data:` address. */
  preview?: string;
  /** Why it is not uploaded: a `FileProblem`, or the error of the upload. */
  problem?: unknown;
}

/** Why no photo came: the person did not allow the camera, or the phone could not open it. */
export type PickFailure = { reason: 'refused'; canAskAgain: boolean } | { reason: 'notOpened' };

/** The server looked at this photo and does not want it: sending it again changes nothing. If it only ran out of time, the next try may work (B-084). */
const refusedForGood = (error: unknown) =>
  error instanceof ApiError &&
  ['FILE_REFUSED', 'FILE_TOO_LARGE'].includes(error.code) &&
  error.details.reason !== 'TOOK_TOO_LONG';

/**
 * The photos of a form on the phone, the twin of the web `useFileUploads` with the same rules (B-058, B-068): each photo is made small and uploaded at
 * once, one after the other; a failed one stays in the list until the person removes it or tries again; the form calls `confirmSave()` before it sends.
 *
 * What the camera or the gallery gave is never sent and is deleted as soon as the small picture is made. The small picture is deleted when it is uploaded,
 * when the photo is removed and when the form is left (AC-3.7); after a failed upload it waits for "Try again".
 */
export function usePhotoUploads(options: {
  limits: FileLimits;
  upload: (file: PhoneFile) => Promise<{ id: string; kind: FileKindName }>;
  /** Takes back an upload that no record uses. A failure is ignored: the server deletes such files by itself. */
  discard: (id: string) => Promise<unknown>;
}) {
  const [items, setItems] = useState<PhotoItem[]>([]);
  const [saveRefused, setSaveRefused] = useState(false);
  const [pickFailure, setPickFailure] = useState<PickFailure | null>(null);
  const latest = useRef(options);
  latest.current = options;
  const next = useRef(0);
  const queue = useRef<Promise<void>>(Promise.resolve());
  const picking = useRef(false);
  const left = useRef(false);
  /** The one copy of each item that is on the phone now. An item without one was uploaded, failed for good, was removed, or its form was left. */
  const copies = useRef(new Map<string, { uri: string; small: boolean }>());

  const drop = (key: string) => {
    const copy = copies.current.get(key);
    copies.current.delete(key);
    if (copy) forgetPhoto(copy.uri);
  };

  useEffect(() => {
    left.current = false;
    const all = copies.current;
    return () => {
      left.current = true;
      for (const { uri } of all.values()) forgetPhoto(uri);
      all.clear();
    };
  }, []);

  const send = async (key: string) => {
    const { limits, upload, discard } = latest.current;
    const put = (patch: Partial<PhotoItem>) =>
      setItems((all) => all.map((i) => (i.key === key ? { ...i, ...patch } : i)));
    let copy = copies.current.get(key);
    if (!copy) return;
    if (!copy.small) {
      const ready = await shrinkPhoto(copy.uri, limits);
      const wanted = copies.current.has(key);
      drop(key);
      if ('problem' in ready) return put({ problem: ready.problem });
      // taken away, or the form was left, while it was made small
      if (!wanted) return forgetPhoto(ready.uri);
      copy = { uri: ready.uri, small: true };
      copies.current.set(key, copy);
      put({ preview: ready.preview });
    }
    try {
      const stored = await upload(photoFile(copy.uri));
      if (!copies.current.has(key)) return void discard(stored.id).catch(() => undefined);
      drop(key);
      put({ id: stored.id });
    } catch (problem) {
      if (refusedForGood(problem)) drop(key);
      put({ problem });
    }
  };
  const enqueue = (key: string) => void (queue.current = queue.current.then(() => send(key)));

  /** Opens the camera or the gallery and gives the new copy; null when there is none. */
  const pick = async (source: PhotoSource): Promise<string | null> => {
    if (picking.current) return null;
    picking.current = true;
    setPickFailure(null);
    try {
      const photo = await pickPhoto(source);
      if (photo && 'refused' in photo) {
        setPickFailure({ reason: 'refused', canAskAgain: photo.canAskAgain });
        return null;
      }
      if (photo && left.current) forgetPhoto(photo.uri);
      return left.current ? null : (photo?.uri ?? null);
    } catch {
      setPickFailure({ reason: 'notOpened' });
      return null;
    } finally {
      picking.current = false;
    }
  };

  /** No place for one more. A failed photo keeps its place until it is removed. */
  const full = items.length >= options.limits.maxFiles;

  const add = async (source: PhotoSource) => {
    if (full) return;
    const uri = await pick(source);
    if (uri === null) return;
    next.current += 1;
    const key = `photo-${next.current}`;
    copies.current.set(key, { uri, small: false });
    setItems((all) => [...all, { key, source }]);
    setSaveRefused(false);
    enqueue(key);
  };

  /** Sends the photo again; when the photo itself could not be used, a new one takes its place. */
  const retry = async (key: string) => {
    const item = items.find((i) => i.key === key);
    if (!item?.problem) return;
    if (!copies.current.has(key)) {
      const uri = await pick(item.source);
      if (uri === null) return;
      copies.current.set(key, { uri, small: false });
    }
    setItems((all) => all.map((i) => (i.key === key ? { key, source: item.source } : i)));
    setSaveRefused(false);
    enqueue(key);
  };

  const remove = (key: string) => {
    drop(key);
    const item = items.find((i) => i.key === key);
    setItems((all) => all.filter((i) => i.key !== key));
    if (item?.id) void options.discard(item.id).catch(() => undefined);
  };

  /** A photo is still on its way: the form must not be sent now. */
  const busy = items.some((i) => !i.id && !i.problem);
  const notUploaded = items.some((i) => i.problem);

  return {
    items,
    add,
    retry,
    remove,
    full,
    busy,
    notUploaded,
    pickFailure,
    /** "Send" was pressed with a failed photo: `PhotoUploadList` then asks to remove it or to choose it again. */
    saveRefused: saveRefused && notUploaded,
    /** May the record be saved with exactly the photos of the list? */
    confirmSave: (): boolean => {
      if (!busy && notUploaded) setSaveRefused(true);
      return !busy && !notUploaded;
    },
    fileIds: items.flatMap((i) => (i.id ? [i.id] : [])),
  };
}
