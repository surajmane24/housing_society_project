'use client';

import { describeError, useDownloadBillPdf, useDownloadReceipt } from '@hsp/shared/api';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { Button } from '@/components/ui/button';
import { saveDownload } from '@/lib/saveDownload';

/**
 * "Download receipt" / "Download PDF" (F-005 US-13, US-14): asks the server for the PDF with the login of the person (never a public
 * link), hands the file to the browser's "save", and says in words when it did not work. `mine` uses the resident's own address.
 */
export function DownloadPdfButton({
  kind,
  id,
  mine = false,
}: {
  kind: 'receipt' | 'bill';
  id: string;
  mine?: boolean;
}) {
  const { t } = useTranslation();
  const client = useHspClient();
  const receipt = useDownloadReceipt(client);
  const bill = useDownloadBillPdf(client);
  const job = kind === 'receipt' ? receipt : bill;
  return (
    <>
      <Button
        variant="outline"
        disabled={job.isPending}
        onClick={() => job.mutate({ id, mine }, { onSuccess: saveDownload })}
      >
        {job.isPending ? t('document.preparing') : t(kind === 'receipt' ? 'document.receipt' : 'document.bill')}
      </Button>
      {job.isError && (
        <p role="alert" className="text-destructive w-full text-sm">
          {describeError(job.error, t) || t('document.failed')}
        </p>
      )}
    </>
  );
}
