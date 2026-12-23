import {
  ApiError,
  describeError,
  downloadExpenseFile,
  expenseDetailRows,
  expenseHistoryRows,
  useExpense,
  type ExpenseFile,
} from '@hsp/shared/api';
import { isPicture } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { ExpenseDecisionSection } from '@/components/expenses/ExpenseDecisionSection';
import { AuthImage } from '@/components/files/AuthImage';
import { DownloadButton } from '@/components/files/DownloadButton';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { DetailsList } from '@/components/list/DetailsList';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** S-47 on the phone: one expense with its files and history, "Approve" and "Reject" (F-007 AC-3.4, 2.6, US-6). Changing and cancelling are on the web (Q15). */
export function ExpenseScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const query = useExpense(useHspClient(), id);
  if (query.isPending)
    return (
      <AppScreen>
        <Text style={styles.muted}>{t('common.loading')}</Text>
      </AppScreen>
    );
  const e = query.data;
  if (!e)
    return (
      <AppScreen>
        <FormAlert>
          {query.error instanceof ApiError && query.error.status === 404
            ? t('expenses.details.notFound')
            : describeError(query.error, t)}
        </FormAlert>
      </AppScreen>
    );
  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header" testID="expense-title">
        {e.vendor}
      </Text>
      <DetailsList rows={expenseDetailRows(e, t)} />
      <Text style={styles.heading} accessibilityRole="header">
        {t('expenses.details.files')}
      </Text>
      {e.files.length === 0 ? (
        <Text style={styles.muted} testID="no-files">
          {t('expenses.details.noFiles')}
        </Text>
      ) : (
        e.files.map((file, index) => <BillFile key={file.id} expenseId={id} file={file} number={index + 1} />)
      )}
      <Text style={styles.heading} accessibilityRole="header">
        {t('expenses.details.history')}
      </Text>
      <DetailsList rows={expenseHistoryRows(e, t)} />
      <ExpenseDecisionSection expense={e} />
    </AppScreen>
  );
}

/** A picture is shown; every file can be downloaded; a PDF is only downloaded (AC-2.6). */
function BillFile({ expenseId, file, number }: { expenseId: string; file: ExpenseFile; number: number }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const load = () => downloadExpenseFile(client, expenseId, file.id);
  const name = t(isPicture(file.kind) ? 'files.picture' : 'files.pdf', { number });
  return (
    <View style={styles.file} testID={`file-${number}`}>
      <Text style={styles.name}>{name}</Text>
      {isPicture(file.kind) ? (
        <AuthImage
          fileKey={[expenseId, file.id]}
          kind={file.kind}
          load={load}
          alt={name}
          width={file.width}
          height={file.height}
        />
      ) : null}
      <DownloadButton
        testID={`download-file-${number}`}
        kind={file.kind}
        label={t('files.downloadNamed', { name })}
        load={load}
        describe={() => t('files.notShown')}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  title: { fontSize: 22, fontWeight: '600', color: colors.text },
  heading: { fontSize: 18, fontWeight: '600', color: colors.text },
  file: { gap: 8 },
  name: { fontSize: 16, fontWeight: '500', color: colors.text },
});
