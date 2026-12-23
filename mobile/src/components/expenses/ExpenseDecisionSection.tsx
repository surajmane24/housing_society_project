import { ApiError, describeExpenseError, useDecideExpense, type ExpenseDetails } from '@hsp/shared/api';
import { formatInr } from '@hsp/shared/format';
import { expenseReasonSchema } from '@hsp/shared/validation';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { confirmAction } from '@/components/form/confirm';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { useSimpleForm } from '@/components/households/useSimpleForm';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/**
 * US-6 on the phone: approve, or reject with a reason, what somebody else sent; the Sender only reads who has to act. The version is the one shown
 * when the person pressed the button, so a later change is never decided unseen (AC-6.4).
 */
export function ExpenseDecisionSection({ expense }: { expense: ExpenseDetails }) {
  const { t } = useTranslation();
  const decide = useDecideExpense(useHspClient(), expense.id);
  const form = useSimpleForm(expenseReasonSchema, { reason: '' });
  /** The version the reason is written for; null while the form is closed. */
  const [rejecting, setRejecting] = useState<number | null>(null);

  const approve = () => {
    const version = expense.version;
    decide.reset();
    confirmAction({
      title: t('expenses.details.approveTitle'),
      text: t('expenses.details.approveText', { vendor: expense.vendor, amount: formatInr(expense.amount) }),
      confirmLabel: t('expenses.details.approve'),
      cancelLabel: t('expenses.details.undecided'),
      onConfirm: () => decide.mutate({ decision: 'approve', version }),
    });
  };
  const close = () => {
    setRejecting(null);
    form.reset();
  };
  const reject = () => {
    const values = form.validate();
    if (!values || rejecting === null) return;
    decide.mutate(
      { decision: 'reject', version: rejecting, reason: values.reason },
      {
        onSuccess: close,
        // the expense is another one now: he has to look at it again
        onError: (error) => {
          if (error instanceof ApiError && error.status === 409) close();
        },
      },
    );
  };

  return (
    <View style={styles.section}>
      {decide.isError ? <FormAlert>{describeExpenseError(decide.error, t)}</FormAlert> : null}
      {expense.waitingFor === 'OTHERS' ? (
        <Text style={styles.waiting} testID="waiting-for">
          {t('expenses.details.waitingForOthers')}
        </Text>
      ) : null}
      {expense.allowed.decide && rejecting === null ? (
        <>
          <Button
            testID="approve"
            label={t('expenses.details.approve')}
            disabled={decide.isPending}
            onPress={approve}
          />
          <Button
            testID="reject"
            variant="outline"
            label={t('expenses.details.reject')}
            disabled={decide.isPending}
            onPress={() => {
              decide.reset();
              setRejecting(expense.version);
            }}
          />
        </>
      ) : null}
      {expense.allowed.decide && rejecting !== null ? (
        <>
          <Text style={styles.waiting}>{t('expenses.details.rejectTitle')}</Text>
          <Text style={styles.muted}>{t('expenses.details.rejectText', { name: expense.senderName ?? '' })}</Text>
          <TextField
            testID="reject-reason"
            label={t('expenses.details.rejectLabel')}
            value={form.values.reason}
            error={form.errors.reason ? t(form.errors.reason) : undefined}
            onChangeText={(reason) => form.set('reason', reason)}
          />
          <Button
            testID="reject-confirm"
            label={t('expenses.details.reject')}
            disabled={decide.isPending}
            onPress={reject}
          />
          <Button
            testID="reject-back"
            variant="outline"
            label={t('expenses.details.undecided')}
            disabled={decide.isPending}
            onPress={close}
          />
        </>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  section: { gap: 12 },
  waiting: { fontSize: 16, fontWeight: '500', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
});
