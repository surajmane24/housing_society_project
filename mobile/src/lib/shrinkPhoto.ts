import type { FileProblem } from '@hsp/shared/format';
import type { FileLimits } from '@hsp/shared/validation';
import { ImageManipulator, SaveFormat, type ImageRef } from 'expo-image-manipulator';
import { forgetPhoto, photoSize, rememberPhoto } from './photoCache';

const PREVIEW_SIDE = 160;
/** The second one only when the first result is too large. */
const QUALITIES = [0.8, 0.6];

export type SmallPhoto =
  | {
      uri: string;
      /** A tiny picture as a `data:` address, so it can be shown after the copy is deleted. */ preview: string;
    }
  | { problem: FileProblem };

/** Draws the picture, at most `side` pixels on the longer side and never larger than it was, and gives everything back afterwards. */
async function drawn<T>(source: string | ImageRef, side: number, use: (picture: ImageRef) => Promise<T>): Promise<T> {
  // the limits are for the decoder: a picture of 50 megapixels is never in the memory as a whole
  const context = ImageManipulator.manipulate(source, { maxWidth: side, maxHeight: side });
  try {
    const picture = await context.renderAsync();
    try {
      return await use(picture);
    } finally {
      picture.release();
    }
  } finally {
    context.release();
  }
}

async function previewOf(picture: ImageRef): Promise<string> {
  const saved = await drawn(picture, PREVIEW_SIDE, (small) =>
    small.saveAsync({ format: SaveFormat.JPEG, compress: 0.6, base64: true }),
  );
  forgetPhoto(saved.uri);
  return `data:image/jpeg;base64,${saved.base64 ?? ''}`;
}

/**
 * Makes the picture that is sent (AC-3.6, ADR-017 amendment E). Every photo goes through here, also a small one: the result is a new JPEG made of pixels,
 * so HEIC becomes JPEG and neither the place nor the camera data of the original is in it. The copy at `uri` is not touched.
 */
export async function shrinkPhoto(uri: string, limits: FileLimits): Promise<SmallPhoto> {
  try {
    return await drawn(uri, limits.maxSide, async (picture): Promise<SmallPhoto> => {
      const preview = await previewOf(picture);
      for (const compress of QUALITIES) {
        const saved = await picture.saveAsync({ format: SaveFormat.JPEG, compress });
        rememberPhoto(saved.uri);
        if (photoSize(saved.uri) <= limits.maxBytes) return { uri: saved.uri, preview };
        forgetPhoto(saved.uri);
      }
      return { problem: 'TOO_LARGE' };
    });
  } catch {
    return { problem: 'UNREADABLE' };
  }
}
