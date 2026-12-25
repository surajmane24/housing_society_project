import { act, renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { useFileUploads } from './useFileUploads';

const limits = {
  kinds: ['JPEG', 'PNG', 'PDF'],
  maxBytes: 5 * 1024 * 1024,
  maxFiles: 2,
  maxPixels: 50e6,
  maxSide: 2000,
};
const pdf = (name: string) => new File(['%PDF-1.7\n%%EOF'], name);
const stored = (id: string) => ({ id, kind: 'PDF' as const });

const uploads = (upload: (file: Blob) => Promise<{ id: string; kind: 'PDF' }>) =>
  renderHook(() => useFileUploads({ limits: limits as never, upload, discard: () => Promise.resolve() })).result;
type Uploads = ReturnType<typeof uploads>;

const press = (files: Uploads) => {
  let may = true;
  act(() => {
    may = files.current.confirmSave();
  });
  return may;
};
const choose = async (files: Uploads, ...chosen: File[]) => {
  act(() => files.current.add(chosen));
  await waitFor(() => expect(files.current.busy).toBe(false));
};

describe('confirmSave (B-058; F-008 AC-1.13 to 1.16): a form is never saved without a file that is in its list', () => {
  it('says yes without files and with uploaded files', async () => {
    const files = uploads(() => Promise.resolve(stored('a')));
    expect(press(files)).toBe(true);
    await choose(files, pdf('a.pdf'));
    expect(press(files)).toBe(true);
    expect(files.current).toMatchObject({ fileIds: ['a'], notUploaded: false, saveRefused: false });
  });

  it('says no after a failed upload until the file is removed', async () => {
    const files = uploads(() => Promise.reject(new Error('503')));
    await choose(files, pdf('a.pdf'));
    expect(files.current).toMatchObject({ notUploaded: true, saveRefused: false, fileIds: [] });
    expect(press(files)).toBe(false);
    expect(files.current.saveRefused).toBe(true);
    expect(files.current.items).toHaveLength(1);
    act(() => files.current.remove(files.current.items[0]!.key));
    expect(files.current).toMatchObject({ notUploaded: false, saveRefused: false });
    expect(press(files)).toBe(true);
  });

  it('says yes when the file is chosen again and arrives; the old refusal is gone', async () => {
    const upload = vi.fn().mockRejectedValueOnce(new Error('503')).mockResolvedValue(stored('b'));
    const files = uploads(upload);
    await choose(files, pdf('a.pdf'));
    expect(press(files)).toBe(false);
    await choose(files, pdf('a.pdf'));
    expect(files.current).toMatchObject({ fileIds: ['b'], saveRefused: false });
    expect(press(files)).toBe(true);
  });

  it('a file that fails again is not blamed on the save before', async () => {
    const files = uploads(() => Promise.reject(new Error('503')));
    await choose(files, pdf('a.pdf'));
    press(files);
    await choose(files, pdf('a.pdf'));
    expect(files.current).toMatchObject({ notUploaded: true, saveRefused: false });
  });

  it.each([
    ['empty', [new File([], 'a.pdf')], []],
    ['of a kind that is not accepted', [new File(['GIF89a, a picture'], 'a.gif')], []],
    ['too large', [new File([new Uint8Array(limits.maxBytes + 1)], 'a.pdf')], []],
    ['one too many', [pdf('a.pdf'), pdf('b.pdf'), pdf('c.pdf')], ['id', 'id']],
  ])('says no with a file that is %s', async (_, chosen, fileIds) => {
    const files = uploads(() => Promise.resolve(stored('id')));
    await choose(files, ...chosen);
    expect(files.current.fileIds).toEqual(fileIds);
    expect(press(files)).toBe(false);
    expect(files.current.saveRefused).toBe(true);
  });

  it('says no while a file is on its way, without blaming it (AC-1.15)', async () => {
    let arrive: (f: { id: string; kind: 'PDF' }) => void = () => undefined;
    const files = uploads(() => new Promise((resolve) => (arrive = resolve)));
    act(() => files.current.add([pdf('a.pdf')]));
    expect(files.current.busy).toBe(true);
    expect(press(files)).toBe(false);
    expect(files.current.saveRefused).toBe(false);
    await waitFor(() => expect(files.current.items[0]!.kind).toBe('PDF'));
    act(() => arrive(stored('a')));
    await waitFor(() => expect(files.current.busy).toBe(false));
    expect(press(files)).toBe(true);
  });
});
