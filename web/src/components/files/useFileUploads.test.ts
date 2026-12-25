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

const inList = (files: Uploads) => files.current.items.map((i) => [i.localName, Boolean(i.problem)]);
const removeByName = (files: Uploads, name: string) =>
  act(() => files.current.remove(files.current.items.find((i) => i.localName === name)!.key));

describe('a failed file stays in the list (B-068; F-009 AC-1.12, AC-1.13)', () => {
  const firstFails = () => vi.fn().mockRejectedValueOnce(new Error('503')).mockResolvedValue(stored('good'));

  it('another file chosen afterwards does not hide it, and the save stays refused until it is removed', async () => {
    const files = uploads(firstFails());
    await choose(files, pdf('a.pdf'));
    await choose(files, pdf('b.pdf'));
    expect(inList(files)).toEqual([
      ['a.pdf', true],
      ['b.pdf', false],
    ]);
    expect(files.current).toMatchObject({ fileIds: ['good'], notUploaded: true });
    expect(press(files)).toBe(false);
    expect(files.current.saveRefused).toBe(true);
    removeByName(files, 'a.pdf');
    expect(inList(files)).toEqual([['b.pdf', false]]);
    expect(press(files)).toBe(true);
  });

  it('the same name chosen again takes its place, whatever else is chosen with it', async () => {
    const files = uploads(firstFails());
    await choose(files, pdf('a.pdf'));
    await choose(files, pdf('b.pdf'), pdf('a.pdf'));
    expect(inList(files)).toEqual([
      ['a.pdf', false],
      ['b.pdf', false],
    ]);
    expect(press(files)).toBe(true);
  });

  it('a good file of the same name is not replaced', async () => {
    const files = uploads(() => Promise.resolve(stored('id')));
    await choose(files, pdf('a.pdf'));
    await choose(files, pdf('a.pdf'));
    expect(inList(files)).toEqual([
      ['a.pdf', false],
      ['a.pdf', false],
    ]);
  });

  it('two failed files of one name are replaced one by one', async () => {
    const files = uploads(() => Promise.reject(new Error('503')));
    await choose(files, pdf('a.pdf'), pdf('a.pdf'));
    expect(files.current.items).toHaveLength(2);
    await choose(files, pdf('a.pdf'), pdf('a.pdf'));
    expect(files.current.items).toHaveLength(2);
    expect(new Set(files.current.items.map((i) => i.key)).size).toBe(2);
  });

  it('a file beyond the limit stays until it is removed, and takes no place itself', async () => {
    const files = uploads(() => Promise.resolve(stored('id')));
    await choose(files, pdf('a.pdf'), pdf('b.pdf'), pdf('c.pdf'));
    expect(files.current.items[2]).toMatchObject({ localName: 'c.pdf', problem: 'TOO_MANY' });
    removeByName(files, 'a.pdf');
    await choose(files, pdf('d.pdf'));
    expect(inList(files)).toEqual([
      ['b.pdf', false],
      ['c.pdf', true],
      ['d.pdf', false],
    ]);
    expect(press(files)).toBe(false);
    removeByName(files, 'c.pdf');
    expect(press(files)).toBe(true);
  });
});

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
