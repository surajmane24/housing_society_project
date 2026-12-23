import { describeError, useDownloadBillPdf, useDownloadReceipt } from '@hsp/shared/api';
import { useTranslation } from 'react-i18next';
import { DownloadButton } from '@/components/files/DownloadButton';
import { useHspClient } from '@/providers';

/**
 * "Download receipt" / "Download PDF" on the phone (F-005 US-13, US-14): the PDF is fetched with the login of the person and handed
 * to the share sheet (design 6.3). `mine` uses the resident's own address.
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
    <DownloadButton
      testID={`download-${kind}`}
      kind="PDF"
      label={t(kind === 'receipt' ? 'document.receipt' : 'document.bill')}
      load={() => job.mutateAsync({ id, mine })}
      describe={(error) => describeError(error, t) || t('document.failed')}
    />
  );
}
