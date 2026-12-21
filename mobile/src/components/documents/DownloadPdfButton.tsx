import { describeError, useDownloadBillPdf, useDownloadReceipt } from '@hsp/shared/api';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { Button } from '@/components/form/Button';
import { saveOrShareFile } from '@/lib/saveOrShareFile';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/**
 * "Download receipt" / "Download PDF" on the phone (F-005 US-13, US-14): the PDF is fetched with the login of the person and handed
 * to the share sheet (design 6.3). A failure is said in words. `mine` uses the resident's own address.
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
  const [shareError, setShareError] = useState(false);
  const failed = job.isError || shareError;
  return (
    <>
      <Button
        testID={`download-${kind}`}
        variant="outline"
        disabled={job.isPending}
        label={job.isPending ? t('document.preparing') : t(kind === 'receipt' ? 'document.receipt' : 'document.bill')}
        onPress={() => {
          setShareError(false);
          job.mutate(
            { id, mine },
            { onSuccess: (file) => void saveOrShareFile(file).catch(() => setShareError(true)) },
          );
        }}
      />
      {failed ? (
        <Text style={styles.error} accessibilityRole="alert" testID={`download-${kind}-error`}>
          {(job.isError ? describeError(job.error, t) : '') || t('document.failed')}
        </Text>
      ) : null}
    </>
  );
}

const styles = StyleSheet.create({ error: { color: colors.danger, fontSize: 14 } });
