import type { PhoneFile } from '@hsp/shared/api';
import { Directory, File, Paths } from 'expo-file-system';
import { useEffect } from 'react';

/**
 * The copies of photos that the app makes on the phone (F-009 AC-3.7, ADR-017 amendment E): what the camera or the gallery gave, and the small picture
 * that is sent. Each one is remembered and deleted as soon as it is not needed; what the app could not delete itself is swept away.
 */
const known = new Set<string>();

/** The folders in the cache where `expo-image-picker` and `expo-image-manipulator` write. Nothing else is in them. */
const FOLDERS = ['ImagePicker', 'ImageManipulator'];

export function rememberPhoto(uri: string): void {
  known.add(uri);
}

/** Deletes one copy. Never fails: what is left is swept away at the next start. */
export function forgetPhoto(uri: string): void {
  known.delete(uri);
  try {
    const file = new File(uri);
    if (file.exists) file.delete();
  } catch {
    // the sweep tries again
  }
}

/** Deletes every copy the app knows of, and what a crash left in the two folders. */
export function forgetAllPhotos(): void {
  for (const uri of [...known]) forgetPhoto(uri);
  for (const name of FOLDERS)
    try {
      const folder = new Directory(Paths.cache, name);
      if (folder.exists) folder.delete();
    } catch {
      // the next start tries again
    }
}

/** At the start of the app and whenever the session ends: logout, logout on all devices, or expired. */
export function usePhotoCleanup(status: string): void {
  useEffect(() => {
    if (status === 'starting' || status === 'signedOut') forgetAllPhotos();
  }, [status]);
}

/** The size of a copy in bytes; 0 when it cannot be read. */
export const photoSize = (uri: string): number => new File(uri).size;

/** A small copy as the part of an upload. It is always a JPEG and has always the same name. */
export const photoFile = (uri: string): PhoneFile => ({
  name: 'photo.jpg',
  type: 'image/jpeg',
  bytes: () => new File(uri).bytes(),
});
