'use client';

import { useExport, type DownloadedFile, type ExportFileFormat } from '@hsp/shared/api';
import { exportProblemText } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { saveDownload } from '@/lib/saveDownload';
import { DownloadButton, DownloadProblem } from './DownloadButton';

/**
 * A report or a list as Excel and as PDF (F-012 US-8 to US-10). The server makes one file of a person at a time, so both buttons wait for the one that
 * was pressed. `what` is what the file is about; after another choice an old message is gone.
 */
export function ExportButtons<T>({
  what,
  download,
  excelLabel,
  excelOnly = false,
}: {
  what: T;
  download: (what: T, format: ExportFileFormat) => Promise<DownloadedFile>;
  excelLabel?: string;
  /** The payments and the expenses have no PDF (AC-10.1, 10.3). */
  excelOnly?: boolean;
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
      {!excelOnly && button('pdf', t('export.pdf'))}
      {job.isError && JSON.stringify(job.variables.what) === JSON.stringify(what) && (
        <DownloadProblem>{exportProblemText(job.error, t)}</DownloadProblem>
      )}
    </div>
  );
}
