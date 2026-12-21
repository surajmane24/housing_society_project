import { ApiError, describeError, useFlatAccount, useMe } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatDateOnly, formatDateTime, formatInr } from '@hsp/shared/format';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { DetailsList } from '@/components/list/DetailsList';
import { OpenDueRows } from '@/components/payments/AllocationRows';
import { FlatPayments } from '@/components/payments/FlatPayments';
import { ReminderPanel } from '@/components/payments/ReminderPanel';
import { SendReminderSheet } from '@/components/payments/SendReminderSheet';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** S-28 on the phone: the account of one flat, its open dues, and the way to record a payment (AC-6.1, 6.4). */
export function FlatAccountScreen({ flatId }: { flatId: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const me = useMe(client).data;
  const account = useFlatAccount(client, flatId);
  const canPay = Boolean(me && hasPermission(me.permissions, 'PAYMENTS_MANAGE'));
  const canRemind = Boolean(me && hasPermission(me.permissions, 'DUES_REMIND'));

  if (account.isPending) {
    return (
      <AppScreen>
        <Text style={styles.muted}>{t('common.loading')}</Text>
      </AppScreen>
    );
  }
  const a = account.data;
  if (!a) {
    return (
      <AppScreen>
        <FormAlert>
          {account.error instanceof ApiError && account.error.status === 404
            ? t('payments.account.loadFailed')
            : describeError(account.error, t)}
        </FormAlert>
      </AppScreen>
    );
  }
  const rows = [
    { key: 'total', label: t('payments.account.totalDues'), value: formatInr(a.totalDues ?? '0') },
    { key: 'advance', label: t('payments.account.advance'), value: formatInr(a.advance ?? '0') },
    { key: 'overdue', label: t('payments.account.overdue'), value: formatInr(a.overdueAmount ?? '0') },
    ...(a.oldestDueDate && (a.daysOverdue ?? 0) > 0
      ? [
          {
            key: 'oldest',
            label: t('payments.account.oldestDue'),
            value: `${formatDateOnly(a.oldestDueDate)} (${t('payments.account.overdueDays', { days: a.daysOverdue })})`,
          },
        ]
      : []),
    ...(a.lastReminder
      ? [
          {
            key: 'lastReminder',
            label: t('payments.account.lastReminderLabel'),
            value: t('payments.account.lastReminder', {
              at: formatDateTime(a.lastReminder.at),
              count: a.lastReminder.recipients,
            }),
            testId: 'last-reminder',
          },
        ]
      : []),
    ...(a.primaryOwnerName ? [{ key: 'owner', label: t('payments.account.owner'), value: a.primaryOwnerName }] : []),
  ];
  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header">
        {t('payments.account.title', { flat: a.flatLabel })}
      </Text>
      <DetailsList rows={rows} />
      {(a.dues ?? []).length === 0 ? (
        <Text style={styles.muted}>{t('payments.account.noDues')}</Text>
      ) : (
        <OpenDueRows dues={a.dues ?? []} onOpenBill={(id) => router.push(`/bills/${id}`)} />
      )}
      <FlatPayments flatId={flatId} />
      {canPay ? (
        <Button
          testID="record-payment"
          label={t('payments.account.recordPayment')}
          onPress={() => router.push(`/dues/${flatId}/pay`)}
        />
      ) : null}
      {canRemind && Number(a.totalDues ?? 0) > 0 ? (
        <SendReminderSheet flatId={flatId} flatLabel={a.flatLabel ?? ''} />
      ) : null}
      <ReminderPanel account={a} />
      <Button
        testID="view-bills"
        variant="outline"
        label={t('payments.account.viewBills')}
        onPress={() => router.push('/bills')}
      />
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  muted: { color: colors.muted, fontSize: 14 },
  title: { fontSize: 22, fontWeight: '600', color: colors.text },
});
