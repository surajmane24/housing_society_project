import type { HspClient } from './client';
import { ApiError } from './errors';
import type { components } from './schema';
import type { FlatFilters } from './structure';

export type ImportPreview = components['schemas']['ImportPreview'];
export type ImportResult = components['schemas']['ImportResult'];
export type ImportCounts = components['schemas']['ImportCounts'];
export type ImportRowMessage = components['schemas']['RowMessage'];

/** A file the server sent: the bytes and the name it suggested (`Content-Disposition`). */
export interface DownloadedFile {
  blob: Blob;
  fileName: string;
}

/** What the server accepts (design 5.5, E-11): one `.xlsx` of at most 5 MB. Also checked in the browser (AC-11.2). */
export const IMPORT_MAX_BYTES = 5 * 1024 * 1024;
/** The formats of an export (F-012 AC-11.2), as the server takes them. */
export type ExportFileFormat = 'xlsx' | 'pdf';
export const XLSX_TYPE = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';

/** The file name from a `Content-Disposition` header, or the fallback. Only the plain `filename="..."` form is used by the server. */
export function fileNameFrom(header: string | null | undefined, fallback: string): string {
  const match = header ? /filename\*?=(?:UTF-8'')?"?([^";]+)"?/i.exec(header) : null;
  const name = match?.[1] ? decodeURIComponent(match[1]).replace(/[\\/]/g, '_').trim() : '';
  return name || fallback;
}

/** Why a chosen file is refused in the browser, before it is sent; `null` when it is fine. */
export function importFileProblem(file: { name: string; size: number }): 'notXlsx' | 'tooLarge' | 'empty' | null {
  if (!/\.xlsx$/i.test(file.name)) return 'notXlsx';
  if (file.size <= 0) return 'empty';
  if (file.size > IMPORT_MAX_BYTES) return 'tooLarge';
  return null;
}

/**
 * A file on a phone as a part of an upload. The `fetch` of the phone app (Expo SDK 58) takes an object with `bytes()` and refuses the `{ uri }`
 * object of older React Native. `name` is one the app made, never the name on the person's device. A browser cannot send this.
 */
export interface PhoneFile {
  name: string;
  type: string;
  bytes: () => Promise<Uint8Array>;
}
const isPhoneFile = (value: Blob | PhoneFile): value is PhoneFile => 'bytes' in value && !(value instanceof Blob);

/** The body of an upload. With `fileName` every blob is sent under that name, so the name on the person's device never leaves it (F-007 AC-2.5). */
export const multipart = (fields: Record<string, string | Blob | PhoneFile>, fileName?: string) => (): FormData => {
  const form = new FormData();
  for (const [key, value] of Object.entries(fields))
    if (typeof value === 'string') form.append(key, value);
    else if (isPhoneFile(value)) form.append(key, value as never);
    else if (fileName) form.append(key, value, fileName);
    else form.append(key, value);
  return form;
};

export async function download(
  response: Response | undefined,
  blob: Blob | undefined,
  fallbackName: string,
): Promise<DownloadedFile> {
  if (!blob || !response) throw new Error('Empty response');
  return { blob, fileName: fileNameFrom(response.headers.get('content-disposition'), fallbackName) };
}

/**
 * The export of a list that needs a period (F-012 AC-10.1, AC-10.3) stops here without one: nothing is sent. The same error as the server's own, so a
 * screen has one way to say it (`exportProblemText`).
 */
export function exportPeriodError(reason: 'MISSING' | 'TOO_LONG', maxDays?: number): ApiError {
  return new ApiError({
    status: 400,
    code: 'EXPORT_PERIOD_REQUIRED',
    message: 'The export needs a period',
    details: { reason, ...(maxDays === undefined ? {} : { maxDays }) },
  });
}

/** The empty import template (AC-11.1). */
export async function downloadImportTemplate(client: HspClient): Promise<DownloadedFile> {
  const { data, response } = await client.GET('/api/v1/flat-imports/template', { parseAs: 'blob' });
  return download(response, data as Blob | undefined, 'hsp-flats-import-template.xlsx');
}

/** The check of a file: counts, errors and warnings, nothing is saved (AC-11.2). */
export async function previewImport(client: HspClient, file: File): Promise<ImportPreview> {
  const { data } = await client.POST('/api/v1/flat-imports/preview', {
    body: { file: '' } as never,
    bodySerializer: multipart({ file }),
  });
  if (!data) throw new Error('Empty response');
  return data;
}

/** The import: the file is checked again on the server; `fileHash` is the hash of the preview (AC-11.4, E-13). */
export async function runImport(client: HspClient, file: File, fileHash: string): Promise<ImportResult> {
  const { data } = await client.POST('/api/v1/flat-imports', {
    params: { query: { fileHash } },
    body: { file: '' } as never,
    bodySerializer: multipart({ file }),
  });
  if (!data) throw new Error('Empty response');
  return data;
}

/** The uploaded file with the errors written next to each row (AC-11.3). */
export async function downloadImportErrorFile(client: HspClient, file: File): Promise<DownloadedFile> {
  const { data, response } = await client.POST('/api/v1/flat-imports/error-file', {
    body: { file: '' } as never,
    bodySerializer: multipart({ file }),
    parseAs: 'blob',
  });
  return download(response, data as Blob | undefined, 'import-errors.xlsx');
}

/** The flats of the list as Excel, with the filters of the list and without paging (AC-12.1). */
export async function exportFlats(client: HspClient, filters: FlatFilters = {}): Promise<DownloadedFile> {
  const { search, wingId, type, use, occupancy } = filters;
  const { data, response } = await client.GET('/api/v1/flats/export', {
    params: {
      query: {
        ...(search ? { search } : {}),
        ...(wingId ? { wingId } : {}),
        ...(type ? { type } : {}),
        ...(use ? { use } : {}),
        ...(occupancy ? { occupancy } : {}),
      },
    },
    parseAs: 'blob',
  });
  return download(response, data as Blob | undefined, 'flats.xlsx');
}

/** Seen from the preview: how many rows of the file will add something (for the "Import" button text). */
export function importAddsAnything(counts: ImportCounts): boolean {
  return counts.newWings + counts.newFlats + counts.newPeople + counts.newLinks > 0;
}

/** The receipt of a payment as PDF (F-005 AC-13.1). `mine`: the resident's own address (`/my-payments`), which hides what he may not see. */
export async function downloadReceipt(client: HspClient, id: string, mine = false): Promise<DownloadedFile> {
  const { data, response } = mine
    ? await client.GET('/api/v1/my-payments/{id}/receipt', { params: { path: { id } }, parseAs: 'blob' })
    : await client.GET('/api/v1/payments/{id}/receipt', { params: { path: { id } }, parseAs: 'blob' });
  return download(response, data as Blob | undefined, 'Receipt.pdf');
}

/** A bill as PDF (F-005 AC-14.1); `mine` for the resident's own address (`/my-bills`). */
export async function downloadBillPdf(client: HspClient, id: string, mine = false): Promise<DownloadedFile> {
  const { data, response } = mine
    ? await client.GET('/api/v1/my-bills/{id}/pdf', { params: { path: { id } }, parseAs: 'blob' })
    : await client.GET('/api/v1/bills/{id}/pdf', { params: { path: { id } }, parseAs: 'blob' });
  return download(response, data as Blob | undefined, 'Bill.pdf');
}
