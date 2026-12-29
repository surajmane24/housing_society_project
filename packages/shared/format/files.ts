import { ApiError, describeError, type Translate } from '../api/errors';
import { formatWait } from './wait';

/** The kinds of file HSP stores (backend `FileKind`), with the only content types a picture or a shared file ever gets. */
export const FILE_KINDS = {
  JPEG: 'image/jpeg',
  PNG: 'image/png',
  PDF: 'application/pdf',
} as const;
export type FileKindName = keyof typeof FILE_KINDS;
export type PictureKind = Exclude<FileKindName, 'PDF'>;

export const isPicture = (kind: FileKindName): kind is PictureKind => kind !== 'PDF';

/** The content of a blob as base64. The blob of React Native has no `arrayBuffer`, only its `FileReader` can read it. */
export async function blobToBase64(blob: Blob): Promise<string> {
  if (typeof blob.arrayBuffer === 'function') {
    const bytes = new Uint8Array(await blob.arrayBuffer());
    let text = '';
    // in pieces: one call with millions of arguments would overflow the stack
    for (let i = 0; i < bytes.length; i += 0x8000) text += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
    return btoa(text);
  }
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result).split(',')[1] ?? '');
    reader.onerror = () => reject(reader.error ?? new Error('The file cannot be read'));
    reader.readAsDataURL(blob);
  });
}

/**
 * A picture as a `data:` address for an `<img>` (F-007 D-1: the content security policy allows no `blob:` address and no storage host). The type
 * comes from the kind the API named, never from the blob, so it is always one of two constants.
 */
export async function blobToDataUrl(blob: Blob, kind: PictureKind): Promise<string> {
  return `data:${kind === 'PNG' ? FILE_KINDS.PNG : FILE_KINDS.JPEG};base64,${await blobToBase64(blob)}`;
}

/** Why a file is not accepted: the `reason` of `FILE_REFUSED`, or what the app finds itself before it sends the file. */
export const FILE_PROBLEMS = [
  'EMPTY',
  'TYPE',
  'UNREADABLE',
  'TOOK_TOO_LONG',
  'TOO_MANY_PIXELS',
  'VIRUS',
  'TOO_LARGE',
  'TOO_MANY',
] as const;
export type FileProblem = (typeof FILE_PROBLEMS)[number];

/** `limit` of a 429 that ends in seconds: another file, or another request, of the person is still being worked on. */
const AT_THE_SAME_MOMENT = ['file-transfers', 'requests-at-a-time'];

/** The limits a text can name. */
export interface FileLimitTexts {
  maxFiles: number;
  maxMegabytes: number;
}

/**
 * What to tell a person whose file was refused (AC-2.2): a problem found by the app, or the error of the upload. `RATE_LIMITED` and
 * `FILE_TOO_LARGE` have other words here than for login codes and imports.
 */
export function fileProblemText(problem: unknown, t: Translate, limits: FileLimitTexts): string {
  const text = (reason: FileProblem) =>
    t(`files.problem.${reason}`, { max: limits.maxFiles, size: limits.maxMegabytes }) as string;
  if (FILE_PROBLEMS.includes(problem as FileProblem)) return text(problem as FileProblem);
  if (problem instanceof ApiError) {
    if (problem.code === 'FILE_TOO_LARGE') return text('TOO_LARGE');
    if (problem.code === 'FILE_REFUSED' && FILE_PROBLEMS.includes(problem.details.reason as FileProblem))
      return text(problem.details.reason as FileProblem);
    // too many at the same moment has a text of its own (B-107, B-120); every other limit of an upload is one of an hour
    if (problem.code === 'RATE_LIMITED' && !AT_THE_SAME_MOMENT.includes(problem.details.limit as string))
      return t('files.uploadLimit', {
        wait: formatWait(Number(problem.details.retryAfterSeconds) || 3600, t),
      }) as string;
  }
  return describeError(problem, t);
}

/**
 * What to tell a person whose export was refused (F-012 3.3). `RATE_LIMITED` has other words here than for login codes, and a list that is too long
 * for a PDF can still be made as Excel (AC-9.5). A period that is missing has the text of its code; one that is too long names the limit (AC-10.1).
 */
export function exportProblemText(problem: unknown, t: Translate): string {
  if (problem instanceof ApiError) {
    // with a name it is the limit of the reports, not the one of the files (B-004)
    if (problem.code === 'RATE_LIMITED' && problem.details.limit === undefined)
      return t('export.limit', { wait: formatWait(Number(problem.details.retryAfterSeconds) || 3600, t) }) as string;
    if (problem.code === 'EXPORT_TOO_LARGE' && problem.details.reason === 'PDF_ROWS')
      return t('export.tooLongForPdf') as string;
    if (problem.code === 'EXPORT_TOOK_TOO_LONG' && problem.details.reason === 'NO_PERIOD')
      return t('export.tookTooLong') as string;
    if (problem.code === 'EXPORT_PERIOD_REQUIRED' && problem.details.reason === 'TOO_LONG')
      return t('export.periodTooLong', { max: problem.details.maxDays }) as string;
  }
  return describeError(problem, t);
}
