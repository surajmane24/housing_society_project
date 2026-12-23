import { EXPENSE_FILE_LIMITS } from '@hsp/shared/validation';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { shrinkImage } from './shrinkImage';

const MB = 1024 * 1024;
const file = (size: number, type = 'image/jpeg') => ({ size, type }) as Blob;
/** The canvases that were encoded: size, type, quality, and whether they were painted white first. */
let encoded: { width: number; height: number; type: string; quality: number; white: boolean }[];
let sizes: number[];
const close = vi.fn();
const picture = (width: number, height: number) =>
  vi.stubGlobal(
    'createImageBitmap',
    vi.fn(async () => ({ width, height, close })),
  );

beforeEach(() => {
  encoded = [];
  sizes = [];
  const white = new WeakSet<HTMLCanvasElement>();
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockImplementation(function (this: HTMLCanvasElement) {
    return { drawImage: vi.fn(), fillRect: () => white.add(this) } as never;
  });
  vi.spyOn(HTMLCanvasElement.prototype, 'toDataURL').mockImplementation(function (this: HTMLCanvasElement) {
    return `data:image/jpeg;base64,${this.width}x${this.height}`;
  });
  vi.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation(function (
    this: HTMLCanvasElement,
    done,
    type,
    quality,
  ) {
    encoded.push({ width: this.width, height: this.height, type: type!, quality: quality!, white: white.has(this) });
    done(file(sizes.shift() ?? 1000, type));
  });
});
afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  close.mockClear();
});

describe('shrinkImage (F-007 AC-2.3)', () => {
  it('a phone photo of 12 megapixels and 8 MB gets a longer side of 2,000, upright, in its own type', async () => {
    picture(3000, 4000);
    const result = await shrinkImage(file(8 * MB), 'JPEG', EXPENSE_FILE_LIMITS);
    expect(encoded).toEqual([{ width: 1500, height: 2000, type: 'image/jpeg', quality: 0.85, white: false }]);
    expect(result).toMatchObject({ problem: null, preview: 'data:image/jpeg;base64,120x160' });
    expect(result.blob.size).toBe(1000);
    expect(createImageBitmap).toHaveBeenCalledWith(expect.anything(), { imageOrientation: 'from-image' });
    expect(close).toHaveBeenCalled();
  });

  it('a picture within the limits is sent as it was chosen', async () => {
    picture(2000, 900);
    const chosen = file(MB);
    expect((await shrinkImage(chosen, 'PNG', EXPENSE_FILE_LIMITS)).blob).toBe(chosen);
    expect(encoded).toEqual([]);
  });

  it('a PNG that stays over 5 MB becomes a JPEG on white', async () => {
    picture(4000, 4000);
    sizes = [6 * MB, 2 * MB];
    const result = await shrinkImage(file(20 * MB, 'image/png'), 'PNG', EXPENSE_FILE_LIMITS);
    expect(encoded.map((e) => [e.type, e.white, e.width])).toEqual([
      ['image/png', false, 2000],
      ['image/jpeg', true, 2000],
    ]);
    expect(result.problem).toBeNull();
    expect(result.blob.size).toBe(2 * MB);
  });

  it('more than 50 million pixels are refused before anything is drawn', async () => {
    picture(10_000, 5_001);
    expect((await shrinkImage(file(MB), 'JPEG', EXPENSE_FILE_LIMITS)).problem).toBe('TOO_MANY_PIXELS');
    expect(encoded).toEqual([]);
    expect(close).toHaveBeenCalled();
  });

  it('a picture the browser cannot read goes as it is, unless it is too large', async () => {
    vi.stubGlobal('createImageBitmap', vi.fn().mockRejectedValue(new Error('no')));
    const chosen = file(MB);
    expect(await shrinkImage(chosen, 'JPEG', EXPENSE_FILE_LIMITS)).toEqual({
      blob: chosen,
      preview: null,
      problem: null,
    });
    expect((await shrinkImage(file(6 * MB), 'JPEG', EXPENSE_FILE_LIMITS)).problem).toBe('TOO_LARGE');
  });
});
