import type { DownloadedFile } from '@hsp/shared/api';
import { File, Paths } from 'expo-file-system';
import * as Sharing from 'expo-sharing';

/** A file name that is safe on the phone: letters, digits, dot, dash and underscore only. */
export function safeFileName(name: string): string {
  const cleaned = name.replace(/[^A-Za-z0-9._-]/g, '_').replace(/^\.+/, '');
  return cleaned || 'file.pdf';
}

/**
 * Hands a downloaded file to the phone: written to the cache folder, then the share sheet ("Save to Files", WhatsApp, e-mail ...)
 * (F-005 design 6.3). Returns false when the phone has no share sheet; the file is still in the cache folder then.
 */
export async function saveOrShareFile(file: DownloadedFile): Promise<boolean> {
  const target = new File(Paths.cache, safeFileName(file.fileName));
  if (target.exists) target.delete();
  target.create();
  await target.write(new Uint8Array(await file.blob.arrayBuffer()));
  if (!(await Sharing.isAvailableAsync())) return false;
  await Sharing.shareAsync(target.uri, { mimeType: 'application/pdf', UTI: 'com.adobe.pdf' });
  return true;
}
