import { ApiError, type PhoneFile } from '@hsp/shared/api';
import { PHOTO_FILE_LIMITS } from '@hsp/shared/validation';
import { act, renderHook, waitFor } from '@testing-library/react-native';
import { disk, originalsLeft, phone, resetPhone } from '@/test/phonePhotos';
import { usePhotoUploads } from './usePhotoUploads';

jest.mock('expo-image-picker', () => jest.requireActual('@/test/phonePhotos').picker);
jest.mock('expo-image-manipulator', () => jest.requireActual('@/test/phonePhotos').manipulator);
jest.mock('expo-file-system', () => jest.requireActual('@/test/phonePhotos').fileSystem);

beforeEach(resetPhone);

/** The text the stand-in gives as the bytes of a file says what the file is. */
const sent: string[] = [];
const okUpload = async (file: PhoneFile) => {
  sent.push(`${file.name} ${file.type} ${new TextDecoder().decode(await file.bytes())}`);
  phone.calls.push('upload');
  return { id: `id-${sent.length}`, kind: 'JPEG' as const };
};
const down = () => Promise.reject(new ApiError({ status: 503, code: 'FILE_STORAGE_UNAVAILABLE', message: 'x' }));

async function setup(upload: (file: PhoneFile) => Promise<{ id: string; kind: 'JPEG' }> = okUpload) {
  sent.length = 0;
  const discard = jest.fn(async (id: string) => void id);
  const mocked = jest.fn(upload);
  const hook = await renderHook(() => usePhotoUploads({ limits: PHOTO_FILE_LIMITS, upload: mocked, discard }));
  const now = () => hook.result.current;
  const add = async (source: 'camera' | 'gallery' = 'camera') => {
    await act(async () => now().add(source));
    await waitFor(() => expect(now().busy).toBe(false));
  };
  const retry = async () => {
    await act(async () => now().retry(now().items.find((i) => i.problem)!.key));
    await waitFor(() => expect(now().busy).toBe(false));
  };
  const press = async () => {
    let may = false;
    await act(async () => void (may = now().confirmSave()));
    return may;
  };
  return { ...hook, now, add, retry, press, upload: mocked, discard };
}

describe('photos of a form on the phone (F-009 AC-3.6, AC-3.7, AC-3.9)', () => {
  it('asks, opens the camera, makes the photo small and only then uploads the small one; no copy is left', async () => {
    const s = await setup();
    await s.add();
    expect(phone.calls).toEqual(['ask camera', 'camera', 'save jpeg 0.6 160x120', 'save jpeg 0.8 2000x1500', 'upload']);
    expect(sent).toEqual(['photo.jpg image/jpeg new JPEG']);
    expect(s.now()).toMatchObject({ fileIds: ['id-1'], notUploaded: false });
    expect(s.now().items[0]!.preview).toMatch(/^data:image\/jpeg;base64,/);
    expect(disk.size).toBe(0);
    expect(await s.press()).toBe(true);
  });

  it('the photo of the camera is deleted before the upload starts', async () => {
    const left: number[] = [];
    const s = await setup(async (file) => {
      left.push(originalsLeft(), disk.size);
      return okUpload(file);
    });
    await s.add('gallery');
    expect(left).toEqual([0, 1]);
  });

  it('one upload after the other', async () => {
    let running = 0;
    let most = 0;
    const s = await setup(async (file) => {
      most = Math.max(most, (running += 1));
      await new Promise((done) => setTimeout(done, 20));
      running -= 1;
      return okUpload(file);
    });
    await act(async () => s.now().add('gallery'));
    await act(async () => s.now().add('gallery'));
    await waitFor(() => expect(s.now().fileIds).toEqual(['id-1', 'id-2']));
    expect(most).toBe(1);
  });

  it('a failed photo stays and blocks "Send" until it is removed; then its copy is gone too', async () => {
    const s = await setup(jest.fn(okUpload).mockImplementationOnce(down));
    await s.add();
    await s.add();
    expect(s.now().items.map((i) => Boolean(i.problem))).toEqual([true, false]);
    expect(await s.press()).toBe(false);
    expect(s.now().saveRefused).toBe(true);
    await act(async () => s.now().remove(s.now().items[0]!.key));
    expect(disk.size).toBe(0);
    expect(await s.press()).toBe(true);
    expect(s.now().fileIds).toHaveLength(1);
  });

  it.each([
    ['the server cannot be used', down],
    [
      'the server ran out of time with it (B-084)',
      () =>
        Promise.reject(
          new ApiError({ status: 422, code: 'FILE_REFUSED', message: 'x', details: { reason: 'TOOK_TOO_LONG' } }),
        ),
    ],
  ])('"Try again" sends the small copy again without the camera, and deletes it then: %s', async (_, fails) => {
    const s = await setup(jest.fn(okUpload).mockImplementationOnce(fails));
    await s.add();
    expect([originalsLeft(), disk.size]).toEqual([0, 1]);
    phone.calls = [];
    await s.retry();
    expect(phone.calls).toEqual(['upload']);
    expect(s.now()).toMatchObject({ fileIds: ['id-1'], notUploaded: false });
    expect(disk.size).toBe(0);
  });

  it.each([
    ['the library cannot read it', () => void (phone.unreadable = true), okUpload],
    [
      'the server refuses it',
      () => undefined,
      () => Promise.reject(new ApiError({ status: 422, code: 'FILE_REFUSED', message: 'x' })),
    ],
  ])('%s: no copy stays, and "Try again" takes a new photo in the same place', async (_, before, upload) => {
    const s = await setup(jest.fn(okUpload).mockImplementationOnce(upload));
    before();
    await s.add();
    expect(s.now().notUploaded).toBe(true);
    expect(disk.size).toBe(0);
    phone.unreadable = false;
    phone.calls = [];
    phone.next = null; // goes back: the failed photo stays
    await s.retry();
    expect(s.now()).toMatchObject({ notUploaded: true, fileIds: [] });
    resetPhone();
    s.upload.mockImplementation(okUpload);
    await s.retry();
    expect(phone.calls.slice(0, 2)).toEqual(['ask camera', 'camera']);
    expect(s.now().items).toHaveLength(1);
    expect(s.now().fileIds).toHaveLength(1);
  });

  it('a refused camera or a camera that does not open adds nothing and does not stop the form', async () => {
    const s = await setup();
    phone.permission = { granted: false, canAskAgain: false };
    await s.add();
    expect(s.now()).toMatchObject({ items: [], pickFailure: { reason: 'refused', canAskAgain: false } });
    expect(await s.press()).toBe(true);
    await s.add('gallery');
    expect(s.now()).toMatchObject({ fileIds: ['id-1'], pickFailure: null });
  });

  it('a photo that is removed while it is on its way is taken back', async () => {
    let arrive = () => undefined as void;
    const s = await setup(async (file) => {
      await new Promise<void>((done) => (arrive = done));
      return okUpload(file);
    });
    await act(async () => s.now().add('gallery'));
    await waitFor(() => expect(s.upload).toHaveBeenCalled());
    // the bytes are read by now on a phone; the stand-in reads them late
    const bytes = s.upload.mock.calls[0]![0].bytes;
    s.upload.mock.calls[0]![0].bytes = async () => new Uint8Array(1);
    expect(bytes).toBeDefined();
    await act(async () => s.now().remove(s.now().items[0]!.key));
    expect(disk.size).toBe(0);
    await act(async () => arrive());
    await waitFor(() => expect(s.discard).toHaveBeenCalledWith('id-1'));
    expect(s.now().items).toEqual([]);
  });

  it('leaving the form deletes every copy, also of a failed photo', async () => {
    const s = await setup(down);
    await s.add();
    await s.add();
    expect(disk.size).toBe(2);
    await s.unmount();
    expect(disk.size).toBe(0);
  });

  it('takes three photos and no fourth', async () => {
    const s = await setup();
    await s.add();
    await s.add();
    await s.add();
    expect(s.now().full).toBe(true);
    phone.calls = [];
    await s.add();
    expect(phone.calls).toEqual([]);
    expect(s.now().fileIds).toHaveLength(3);
  });
});
