import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { blobToDataUrl, type PictureKind } from '../../format/files';
import type { HspClient } from '../client';
import {
  downloadBillPdf,
  downloadImportErrorFile,
  downloadReceipt,
  downloadImportTemplate,
  exportFlats,
  previewImport,
  runImport,
  type DownloadedFile,
  type ExportFileFormat,
} from '../files';
import type { FlatFilters } from '../structure';
import { peopleQueryKey } from './people';
import { flatsQueryKey, wingsQueryKey } from './structure';

/** The template, the error file and the export are downloads: nothing is cached, the screen saves the file (`saveDownload`). */
export function useImportTemplate(client: HspClient) {
  return useMutation({ mutationFn: () => downloadImportTemplate(client) });
}

/** The check of a file (S-17 step 2). Saves nothing. */
export function useImportPreview(client: HspClient) {
  return useMutation({ mutationFn: (file: File) => previewImport(client, file) });
}

export function useImportErrorFile(client: HspClient) {
  return useMutation({ mutationFn: (file: File) => downloadImportErrorFile(client, file) });
}

/** The import. The wings, flats and people lists change, so they are loaded again. */
export function useRunImport(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: { file: File; fileHash: string }) => runImport(client, input.file, input.fileHash),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: flatsQueryKey });
      void queryClient.invalidateQueries({ queryKey: wingsQueryKey });
      void queryClient.invalidateQueries({ queryKey: peopleQueryKey });
    },
  });
}

export function useExportFlats(client: HspClient) {
  return useMutation({ mutationFn: (filters: FlatFilters) => exportFlats(client, filters) });
}

/**
 * A report or a list as a file (F-012 E5, E7, E8). `what` is what the file is about (a period, the filters of a list); the screen compares it with
 * `variables.what`, so that a message about one list does not stand beside another.
 */
export function useExport<T>(download: (what: T, format: ExportFileFormat) => Promise<DownloadedFile>) {
  return useMutation({ mutationFn: (v: { what: T; format: ExportFileFormat }) => download(v.what, v.format) });
}

/** A receipt or a bill as PDF; the screen saves the file (`saveDownload` on the web, `saveOrShareFile` on the phone). */
export function useDownloadReceipt(client: HspClient) {
  return useMutation({ mutationFn: (v: { id: string; mine?: boolean }) => downloadReceipt(client, v.id, v.mine) });
}

export function useDownloadBillPdf(client: HspClient) {
  return useMutation({ mutationFn: (v: { id: string; mine?: boolean }) => downloadBillPdf(client, v.id, v.mine) });
}

/**
 * A stored picture as a `data:` address for `AuthImage` (web and phone): fetched with the login of the person at every opening and forgotten when
 * the screen closes. `load` is the download call of the feature, `key` names the file. Not asked again after a failure: the screen says so.
 */
export function useFilePicture(key: readonly string[], kind: PictureKind, load: () => Promise<DownloadedFile>) {
  return useQuery({
    queryKey: ['file-picture', ...key],
    queryFn: async () => blobToDataUrl((await load()).blob, kind),
    staleTime: Infinity,
    gcTime: 0,
    retry: false,
  });
}
