import { useMutation, useQueryClient } from '@tanstack/react-query';
import type { HspClient } from '../client';
import {
  downloadBillPdf,
  downloadImportErrorFile,
  downloadReceipt,
  downloadImportTemplate,
  exportFlats,
  previewImport,
  runImport,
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

/** A receipt or a bill as PDF; the screen saves the file (`saveDownload` on the web, `saveOrShareFile` on the phone). */
export function useDownloadReceipt(client: HspClient) {
  return useMutation({ mutationFn: (v: { id: string; mine?: boolean }) => downloadReceipt(client, v.id, v.mine) });
}

export function useDownloadBillPdf(client: HspClient) {
  return useMutation({ mutationFn: (v: { id: string; mine?: boolean }) => downloadBillPdf(client, v.id, v.mine) });
}
