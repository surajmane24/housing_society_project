import type { DownloadedFile } from '@hsp/shared/api';
import { blobToBase64, FILE_KINDS, type FileKindName } from '@hsp/shared/format';
import { Directory, File, Paths } from 'expo-file-system';
import * as Sharing from 'expo-sharing';
import { useEffect } from 'react';

/** iOS names a type in its own way. */
const UTI: Record<FileKindName, string> = { JPEG: 'public.jpeg', PNG: 'public.png', PDF: 'com.adobe.pdf' };

const sharedFiles = () => new Directory(Paths.cache, 'shared-files');

/** A file name that is safe on the phone: letters, digits, dot, dash and underscore only. */
export function safeFileName(name: string): string {
  const cleaned = name.replace(/[^A-Za-z0-9._-]/g, '_').replace(/^\.+/, '');
  return cleaned || 'file.pdf';
}

/**
 * Hands a downloaded file to the phone: written to `shared-files` in the cache folder, then the share sheet ("Save to Files", WhatsApp, e-mail
 * ...) (F-005 design 6.3). The copy is deleted when the share sheet is done, also after a failure (B-041, F-007 design 6.3). Returns false when
 * the phone has no share sheet; nothing is written then.
 */
export async function saveOrShareFile(file: DownloadedFile, kind: FileKindName = 'PDF'): Promise<boolean> {
  if (!(await Sharing.isAvailableAsync())) return false;
  const folder = sharedFiles();
  folder.create({ intermediates: true, idempotent: true });
  const target = new File(folder, safeFileName(file.fileName));
  try {
    if (target.exists) target.delete();
    target.create();
    // base64, because the blob of React Native gives its bytes only this way
    await target.write(await blobToBase64(file.blob), { encoding: 'base64' });
    await Sharing.shareAsync(target.uri, { mimeType: FILE_KINDS[kind], UTI: UTI[kind] });
    return true;
  } finally {
    if (target.exists) target.delete();
  }
}

/** Empties the folder of shared files: what the app could not delete itself, e.g. because it was closed while the share sheet was open. */
export function clearSharedFiles(): void {
  try {
    const folder = sharedFiles();
    if (folder.exists) folder.delete();
  } catch {
    // the next start tries again
  }
}

/** Empties the folder at the start of the app and whenever the session ends: logout, logout on all devices, or expired. */
export function useSharedFilesCleanup(status: string): void {
  useEffect(() => {
    if (status === 'starting' || status === 'signedOut') clearSharedFiles();
  }, [status]);
}
