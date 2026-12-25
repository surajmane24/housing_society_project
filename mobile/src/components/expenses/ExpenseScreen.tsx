import {
  ApiError,
  describeError,
  downloadExpenseFile,
  expenseDetailRows,
  expenseHistoryRows,
  useExpense,
} from '@hsp/shared/api';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { ExpenseDecisionSection } from '@/components/expenses/ExpenseDecisionSection';
import { StoredFile } from '@/components/files/StoredFile';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { DetailsList } from '@/components/list/DetailsList';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** S-47 on the phone: one expense with its files and history, "Approve" and "Reject" (F-007 AC-3.4, 2.6, US-6). Changing and cancelling are on the web (Q15). */
export function ExpenseScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const query = useExpense(client, id);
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
        e.files.map((file, index) => (
          <StoredFile
            key={file.id}
            ownerId={id}
            file={file}
            number={index + 1}
            load={() => downloadExpenseFile(client, id, file.id)}
          />
        ))
      )}
      <Text style={styles.heading} accessibilityRole="header">
        {t('expenses.details.history')}
      </Text>
      <DetailsList rows={expenseHistoryRows(e, t)} />
      <ExpenseDecisionSection expense={e} />
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  title: { fontSize: 22, fontWeight: '600', color: colors.text },
  heading: { fontSize: 18, fontWeight: '600', color: colors.text },
});
