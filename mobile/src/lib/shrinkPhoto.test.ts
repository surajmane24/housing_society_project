import { PHOTO_FILE_LIMITS } from '@hsp/shared/validation';
import { disk, phone, resetPhone } from '@/test/phonePhotos';
import { choosePhoto } from './pickPhoto';
import { shrinkPhoto } from './shrinkPhoto';

jest.mock('expo-image-picker', () => jest.requireActual('@/test/phonePhotos').picker);
jest.mock('expo-image-manipulator', () => jest.requireActual('@/test/phonePhotos').manipulator);
jest.mock('expo-file-system', () => jest.requireActual('@/test/phonePhotos').fileSystem);

beforeEach(resetPhone);

async function shrink(width: number, height: number, name = 'IMG.jpg') {
  phone.next = { name, width, height, size: 9_000_000 };
  const { uri } = (await choosePhoto()) as { uri: string };
  const result = await shrinkPhoto(uri, PHOTO_FILE_LIMITS);
  return { original: uri, result, made: 'uri' in result ? disk.get(result.uri) : undefined };
}

describe('every photo becomes a small new JPEG before anything is sent (F-009 AC-3.6)', () => {
  it.each([
    ['12 megapixels', 4000, 3000, 'IMG.jpg', 2000, 1500],
    ['50 megapixels, upright', 6120, 8160, 'IMG.jpg', 1500, 2000],
    ['HEIC of an iPhone', 4032, 3024, 'IMG.HEIC', 2000, 1500],
    ['a small picture: written new, not made larger', 800, 600, 'IMG.png', 800, 600],
    ['exactly at the limit', 2000, 1000, 'IMG.jpg', 2000, 1000],
  ])('%s', async (_, width, height, name, newWidth, newHeight) => {
    const { original, result, made } = await shrink(width, height, name);
    expect(made).toMatchObject({ width: newWidth, height: newHeight, kind: 'new JPEG' });
    expect(result).toMatchObject({ preview: 'data:image/jpeg;base64,c21hbGw=' });
    expect((result as { uri: string }).uri).not.toBe(original);
    expect(phone.calls.filter((c) => c.startsWith('save'))).toEqual([
      expect.stringMatching(/^save jpeg 0.6 \d+x\d+$/), // the tiny one for the screen
      `save jpeg 0.8 ${newWidth}x${newHeight}`,
    ]);
    expect(phone.held).toBe(0);
    // the original and the small one; the file of the tiny one is gone
    expect(disk.size).toBe(2);
  });

  it('writes it again with less quality when it is above 5 MB, and deletes the first one', async () => {
    phone.jpegSize = (_w, _h, compress) => (compress === 0.8 ? 5 * 1024 * 1024 + 1 : 5 * 1024 * 1024);
    const { made } = await shrink(4000, 3000);
    expect(made?.size).toBe(5 * 1024 * 1024);
    expect(phone.calls.at(-1)).toBe('save jpeg 0.6 2000x1500');
    expect(disk.size).toBe(2);
  });

  it('says "too large" when that is not enough, and leaves nothing behind', async () => {
    phone.jpegSize = () => 5 * 1024 * 1024 + 1;
    const { original, result } = await shrink(4000, 3000);
    expect(result).toEqual({ problem: 'TOO_LARGE' });
    expect([...disk.keys()]).toEqual([original]);
    expect(phone.held).toBe(0);
  });

  it('says "cannot be read" and gives the memory back when the library fails', async () => {
    phone.unreadable = true;
    const { result } = await shrink(4000, 3000);
    expect(result).toEqual({ problem: 'UNREADABLE' });
    expect(phone.held).toBe(0);
  });
});
