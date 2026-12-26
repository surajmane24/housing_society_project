'use client';

import { useExport, type DownloadedFile, type ExportFileFormat } from '@hsp/shared/api';
import { exportProblemText } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { saveDownload } from '@/lib/saveDownload';
import { DownloadButton, DownloadProblem } from './DownloadButton';

/**
 * A report or a list as Excel and as PDF (F-012 US-8, US-9). The server makes one file of a person at a time, so both buttons wait for the one that
 * was pressed. `what` is what the file is about; after another choice an old message is gone.
 */
export function ExportButtons<T>({
  what,
  download,
  excelLabel,
}: {
  what: T;
  download: (what: T, format: ExportFileFormat) => Promise<DownloadedFile>;
  excelLabel?: string;
}) {
  const { t } = useTranslation();
  const job = useExport(download);
  const button = (format: ExportFileFormat, label: string) => (
    <DownloadButton
      label={label}
      pending={job.isPending && job.variables.format === format}
      disabled={job.isPending}
      onClick={() => job.mutate({ what, format }, { onSuccess: saveDownload })}
    />
  );
  return (
    <div className="flex flex-wrap items-center gap-2">
      {button('xlsx', excelLabel ?? t('export.excel'))}
      {button('pdf', t('export.pdf'))}
      {job.isError && JSON.stringify(job.variables.what) === JSON.stringify(what) && (
        <DownloadProblem>{exportProblemText(job.error, t)}</DownloadProblem>
      )}
    </div>
  );
}
