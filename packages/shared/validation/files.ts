import type { FileKindName, FileProblem } from '../format/files';

/** What a feature accepts; the twin of the backend `FilePolicy`. */
export interface FileLimits {
  kinds: readonly FileKindName[];
  maxBytes: number;
  maxFiles: number;
  /** A larger picture is refused by the server, so it is not made smaller here either. */
  maxPixels: number;
  /** The browser makes a picture smaller until its longer side has this many pixels. */
  maxSide: number;
}

/** Up to five pictures or PDFs of at most 5 MB each: the bills of an expense and the files of a notice (the same policy as on the server). */
export const DOCUMENT_FILE_LIMITS: FileLimits = {
  kinds: ['JPEG', 'PNG', 'PDF'],
  maxBytes: 5 * 1024 * 1024,
  maxFiles: 5,
  maxPixels: 50_000_000,
  maxSide: 2000,
};

/** The `accept` of a file chooser for these limits. */
export const acceptOf = (limits: FileLimits): string =>
  limits.kinds.map((kind) => (kind === 'PDF' ? 'application/pdf' : `image/${kind.toLowerCase()}`)).join(',');

/** So many bytes of the start and of the end of a file say what it is. */
export const FILE_HEAD_BYTES = 8;
export const FILE_TAIL_BYTES = 1024;

const PNG = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a];
const startsWith = (bytes: Uint8Array, signature: number[]) => signature.every((b, i) => bytes[i] === b);
const ascii = (bytes: Uint8Array) => String.fromCharCode(...bytes);

/** The kind of a file by its content, the same signatures as the backend `FileSniffer`; null for anything else, whatever its name. */
export function fileKindOf(head: Uint8Array, tail: Uint8Array): FileKindName | null {
  if (startsWith(head, [0xff, 0xd8, 0xff])) return 'JPEG';
  if (startsWith(head, PNG)) return 'PNG';
  return /^%PDF-[12]\./.test(ascii(head)) && ascii(tail).includes('%%EOF') ? 'PDF' : null;
}

/**
 * Why a chosen file is not sent; null when it may be. A picture over the size limit passes: it is made smaller first and measured then. The
 * server decides again by the content.
 */
export function fileChoiceProblem(
  file: { size: number; head: Uint8Array; tail: Uint8Array },
  limits: FileLimits,
): FileProblem | null {
  if (file.size === 0) return 'EMPTY';
  const kind = fileKindOf(file.head, file.tail);
  if (kind === null || !limits.kinds.includes(kind)) return 'TYPE';
  return kind === 'PDF' && file.size > limits.maxBytes ? 'TOO_LARGE' : null;
}
