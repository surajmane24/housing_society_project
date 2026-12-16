import type { DownloadedFile } from '@hsp/shared/api';

/** Hands a downloaded file to the browser's "save" (an object URL and a click on a link that is not on the page). */
export function saveDownload(file: DownloadedFile): void {
  const url = URL.createObjectURL(file.blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = file.fileName;
  link.rel = 'noopener';
  document.body.appendChild(link);
  link.click();
  link.remove();
  // the browser has started the download by now; the URL is released after a moment
  setTimeout(() => URL.revokeObjectURL(url), 10_000);
}
