import { renderHook } from '@testing-library/react-native';
import { disk, resetPhone } from '@/test/phonePhotos';
import { forgetPhoto, photoFile, rememberPhoto, usePhotoCleanup } from './photoCache';

jest.mock('expo-file-system', () => jest.requireActual('@/test/phonePhotos').fileSystem);

const picture = { size: 1, width: 1, height: 1, kind: 'original' as const };
const put = (uri: string) => {
  disk.set(uri, picture);
  return uri;
};
const LEFT_BY_A_CRASH = ['file:///cache/ImagePicker/a.jpg', 'file:///cache/ImageManipulator/b.jpg'];
const OF_SOMETHING_ELSE = 'file:///cache/shared-files/Receipt.pdf';

beforeEach(resetPhone);

/** The two other situations of AC-3.7, after the upload and when the form is left, are in `usePhotoUploads.test.ts`. */
describe('no copy of a photo stays on the phone (F-009 AC-3.7, B-041)', () => {
  it('at the next start of the app: what a crash left is deleted, and nothing else', async () => {
    [...LEFT_BY_A_CRASH, OF_SOMETHING_ELSE].forEach(put);
    await renderHook(() => usePhotoCleanup('starting'));
    expect([...disk.keys()]).toEqual([OF_SOMETHING_ELSE]);
  });

  it('at logout and at every end of the session, also a copy that lies in another folder; not while logged in', async () => {
    const elsewhere = put('file:///cache/c.jpg');
    rememberPhoto(elsewhere);
    const { rerender } = await renderHook(({ status }: { status: string }) => usePhotoCleanup(status), {
      initialProps: { status: 'signedIn' },
    });
    expect(disk.size).toBe(1);
    await rerender({ status: 'signedOut' });
    expect(disk.size).toBe(0);
  });

  it('one copy; a copy that is gone already is no error', () => {
    const uri = put(LEFT_BY_A_CRASH[0]!);
    forgetPhoto(uri);
    expect(disk.size).toBe(0);
    expect(() => forgetPhoto(uri)).not.toThrow();
  });

  it('the part of an upload has a made name and the type of a JPEG', async () => {
    const file = photoFile(put(LEFT_BY_A_CRASH[1]!));
    expect(file).toMatchObject({ name: 'photo.jpg', type: 'image/jpeg' });
    expect((await file.bytes()).length).toBeGreaterThan(0);
  });
});
