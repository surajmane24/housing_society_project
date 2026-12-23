import type { DownloadedFile } from '@hsp/shared/api';
import type { FileKindName } from '@hsp/shared/format';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { Button } from '@/components/form/Button';
import { saveOrShareFile } from '@/lib/saveOrShareFile';
import { colors } from '@/theme';

/**
 * Downloads a file with the login of the person and hands it to the share sheet: receipts, bills, expense files. A failure is said in words:
 * `describe` for the download, "could not be shared" when the phone has no share sheet or refuses.
 */
export function DownloadButton({
  testID,
  label,
  kind,
  load,
  describe,
}: {
  testID: string;
  label: string;
  kind: FileKindName;
  load: () => Promise<DownloadedFile>;
  describe: (error: unknown) => string;
}) {
  const { t } = useTranslation();
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);

  const run = async () => {
    setProblem(null);
    setBusy(true);
    try {
      const file = await load();
      const shared = await saveOrShareFile(file, kind).catch(() => false);
      if (!shared) setProblem(t('files.notShared'));
    } catch (error) {
      setProblem(describe(error));
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <Button
        testID={testID}
        variant="outline"
        disabled={busy}
        label={busy ? t('document.preparing') : label}
        onPress={() => void run()}
      />
      {problem !== null ? (
        <Text style={styles.error} accessibilityRole="alert" testID={`${testID}-error`}>
          {problem}
        </Text>
      ) : null}
    </>
  );
}

const styles = StyleSheet.create({ error: { color: colors.danger, fontSize: 14 } });
