import type { FileProblem, PictureKind } from '@hsp/shared/format';
import type { FileLimits } from '@hsp/shared/validation';

const TYPES: Record<PictureKind, string> = { JPEG: 'image/jpeg', PNG: 'image/png' };
const QUALITY = 0.85;
const PREVIEW_SIDE = 160;

export interface PreparedPicture {
  /** What is sent: the picture made smaller, or the file as it was chosen. */
  blob: Blob;
  /** A small picture as a `data:` address (never `blob:`, D-1); null when the browser cannot read the picture. */
  preview: string | null;
  problem: FileProblem | null;
}

function draw(picture: ImageBitmap, maxSide: number, white: boolean): HTMLCanvasElement {
  const scale = Math.min(1, maxSide / Math.max(picture.width, picture.height));
  const canvas = document.createElement('canvas');
  canvas.width = Math.max(1, Math.round(picture.width * scale));
  canvas.height = Math.max(1, Math.round(picture.height * scale));
  const context = canvas.getContext('2d');
  if (!context) throw new Error('No canvas');
  if (white) {
    context.fillStyle = '#ffffff';
    context.fillRect(0, 0, canvas.width, canvas.height);
  }
  context.imageSmoothingQuality = 'high';
  context.drawImage(picture, 0, 0, canvas.width, canvas.height);
  return canvas;
}

const encode = (canvas: HTMLCanvasElement, kind: PictureKind) =>
  new Promise<Blob>((resolve, reject) =>
    canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error('Not encoded'))), TYPES[kind], QUALITY),
  );

/**
 * Makes a photo small enough to send (F-007 AC-2.3): the longer side gets at most `maxSide` pixels, upright as the camera meant it. A picture
 * within the limits is sent as chosen. A PNG that is still too large becomes a JPEG on white. If the browser cannot do it, the file goes as it is
 * and the server decides (it makes a clean copy of every picture anyway).
 */
export async function shrinkImage(file: Blob, kind: PictureKind, limits: FileLimits): Promise<PreparedPicture> {
  let blob = file;
  let preview: string | null = null;
  try {
    const picture = await createImageBitmap(file, { imageOrientation: 'from-image' });
    try {
      if (picture.width * picture.height > limits.maxPixels)
        return { blob: file, preview: null, problem: 'TOO_MANY_PIXELS' };
      preview = draw(picture, PREVIEW_SIDE, true).toDataURL(TYPES.JPEG, QUALITY);
      if (Math.max(picture.width, picture.height) > limits.maxSide || file.size > limits.maxBytes) {
        blob = await encode(draw(picture, limits.maxSide, false), kind);
        if (blob.size > limits.maxBytes && kind === 'PNG')
          blob = await encode(draw(picture, limits.maxSide, true), 'JPEG');
      }
    } finally {
      picture.close();
    }
  } catch {
    // not readable here, or no canvas: the file as it is
    blob = file;
  }
  return { blob, preview, problem: blob.size > limits.maxBytes ? 'TOO_LARGE' : null };
}
