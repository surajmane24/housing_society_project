'use client';

import { isPicture, type FileKindName, type FileProblem } from '@hsp/shared/format';
import {
  FILE_HEAD_BYTES,
  FILE_TAIL_BYTES,
  fileChoiceProblem,
  fileKindOf,
  type FileLimits,
} from '@hsp/shared/validation';
import { useCallback, useEffect, useRef, useState } from 'react';
import { shrinkImage } from './shrinkImage';

export interface UploadItem {
  /** Names the item in the list of the screen; not the id of the file. */
  key: string;
  /** The id of the stored file, once it is uploaded. */
  id?: string;
  kind?: FileKindName;
  /** A small picture as a `data:` address. */
  preview?: string | null;
  /** The file belongs to the saved record already: taking it away here only leaves it out of the next save. */
  attached?: boolean;
  /** Why it was refused: a `FileProblem`, or the error of the upload. */
  problem?: unknown;
  /** The name on the person's device, only to say which file was refused. It is never sent or stored. */
  localName?: string;
}

const bytesOf = async (blob: Blob) => new Uint8Array(await blob.arrayBuffer());

/**
 * The files of a form, for every feature with uploads (F-007 US-2): checks each chosen file, makes photos smaller and uploads one after the
 * other at once. A failed file stays in the list until the person removes it or chooses it again. The items outlive a failed save. `upload` and `discard` are the calls of the feature.
 *
 * Every form asks `confirmSave()` before it saves (B-058): a record is never saved without a file that the person sees in the list.
 */
export function useFileUploads(options: {
  limits: FileLimits;
  initial?: { id: string; kind: FileKindName }[];
  upload: (file: Blob) => Promise<{ id: string; kind: FileKindName }>;
  /** Takes back an upload that no record uses. A failure is ignored: the server deletes such files by itself. */
  discard: (id: string) => Promise<unknown>;
}) {
  const [items, setItems] = useState<UploadItem[]>(() =>
    (options.initial ?? []).map((f) => ({ key: f.id, id: f.id, kind: f.kind, attached: true })),
  );
  const [saveRefused, setSaveRefused] = useState(false);
  const latest = useRef(options);
  useEffect(() => {
    latest.current = options;
  });
  const next = useRef(0);
  const queue = useRef<Promise<void>>(Promise.resolve());
  const removed = useRef(new Set<string>());

  const send = useCallback(async (key: string, file: File) => {
    const { limits, upload, discard } = latest.current;
    const put = (patch: Partial<UploadItem>) =>
      setItems((all) => all.map((i) => (i.key === key ? { ...i, ...patch } : i)));
    const gone = () => removed.current.has(key);
    if (gone()) return;
    try {
      const head = await bytesOf(file.slice(0, FILE_HEAD_BYTES));
      const tail = await bytesOf(file.slice(-FILE_TAIL_BYTES));
      const problem: FileProblem | null = fileChoiceProblem({ size: file.size, head, tail }, limits);
      if (problem) return put({ problem });
      const kind = fileKindOf(head, tail)!;
      const ready = isPicture(kind)
        ? await shrinkImage(file, kind, limits)
        : { blob: file as Blob, preview: null, problem: null };
      put({ kind, preview: ready.preview });
      if (ready.problem) return put({ problem: ready.problem });
      if (gone()) return;
      const stored = await upload(ready.blob);
      // taken away while it was on its way
      if (gone()) return void discard(stored.id).catch(() => undefined);
      put({ id: stored.id, kind: stored.kind });
    } catch (problem) {
      put({ problem });
    }
  }, []);

  const add = (files: File[]) => {
    let free = options.limits.maxFiles - items.filter((i) => !i.problem).length;
    const added = files.map((file): { item: UploadItem; file: File } => {
      next.current += 1;
      const item = { key: `new-${next.current}`, localName: file.name };
      if (free > 0) {
        free -= 1;
        return { item, file };
      }
      return { item: { ...item, problem: 'TOO_MANY' satisfies FileProblem }, file };
    });
    // a failed file leaves the list only by "Remove" or when a file of the same name is chosen: the new try takes its place (B-068)
    setItems((all) => {
      const list = [...all];
      for (const { item } of added) {
        const failed = list.findIndex((i) => all.includes(i) && i.problem && i.localName === item.localName);
        if (failed < 0) list.push(item);
        else list[failed] = item;
      }
      return list;
    });
    setSaveRefused(false);
    for (const { item, file } of added)
      if (!item.problem) queue.current = queue.current.then(() => send(item.key, file));
  };

  const remove = (key: string) => {
    removed.current.add(key);
    const item = items.find((i) => i.key === key);
    setItems((all) => all.filter((i) => i.key !== key));
    if (item?.id && !item.attached) void options.discard(item.id).catch(() => undefined);
  };

  /** A file is still on its way: the form must not be saved now. */
  const busy = items.some((i) => !i.id && !i.problem);
  /** A chosen file failed or was refused, and is still in the list. */
  const notUploaded = items.some((i) => i.problem);

  return {
    items,
    add,
    remove,
    busy,
    notUploaded,
    /** "Save" was pressed with such a file: `FileUploadList` then asks to remove it or to choose it again. */
    saveRefused: saveRefused && notUploaded,
    /** May the record be saved with exactly the files of the list? If not because of a failed file, the list says so at that file. */
    confirmSave: (): boolean => {
      if (!busy && notUploaded) setSaveRefused(true);
      return !busy && !notUploaded;
    },
    /** The files the record shall have, in the order of the list. */
    fileIds: items.flatMap((i) => (i.id ? [i.id] : [])),
  };
}
