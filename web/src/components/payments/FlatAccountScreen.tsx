'use client';

import { ApiError, describeError, useFlatAccount, useMe } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatDateOnly, formatDateTime, formatInr } from '@hsp/shared/format';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { FormAlert } from '@/components/form/FormAlert';
import { DetailsList } from '@/components/list/DetailsList';
import { FlatPayments } from '@/components/payments/FlatPayments';
import { OpenDuesList } from '@/components/payments/OpenDuesList';
import { ReminderDialog } from '@/components/payments/ReminderDialog';
import { SendReminderDialog } from '@/components/payments/SendReminderDialog';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/** S-28: the account of one flat: totals, the open dues, and the way to record a payment (AC-6.1, 6.4). */
export function FlatAccountScreen({ flatId }: { flatId: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const account = useFlatAccount(client, flatId);
  const canPay = Boolean(me && hasPermission(me.permissions, 'PAYMENTS_MANAGE'));
  const canRemind = Boolean(me && hasPermission(me.permissions, 'DUES_REMIND'));

  if (account.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  const a = account.data;
  if (!a) {
    return (
      <FormAlert>
        {account.error instanceof ApiError && account.error.status === 404
          ? t('payments.account.loadFailed')
          : describeError(account.error, t)}
      </FormAlert>
    );
  }
  const rows = [
    {
      key: 'total',
      label: t('payments.account.totalDues'),
      value: formatInr(a.totalDues ?? '0'),
      testId: 'total-dues',
    },
    { key: 'advance', label: t('payments.account.advance'), value: formatInr(a.advance ?? '0'), testId: 'advance' },
    {
      key: 'overdue',
      label: t('payments.account.overdue'),
      value: formatInr(a.overdueAmount ?? '0'),
      testId: 'overdue-amount',
    },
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
    <div className="flex flex-col gap-4">
      <BillingTabs />
      <h1 className="text-2xl font-semibold">{t('payments.account.title', { flat: a.flatLabel })}</h1>
      <Card>
        <CardContent className="pt-6">
          <DetailsList rows={rows} />
        </CardContent>
      </Card>
      {(a.dues ?? []).length === 0 ? (
        <p className="text-muted-foreground">{t('payments.account.noDues')}</p>
      ) : (
        <OpenDuesList dues={a.dues ?? []} linkBills />
      )}
      <FlatPayments flatId={flatId} />
      <div className="flex flex-wrap gap-3">
        {canPay && (
          <Link href={`/dues/${flatId}/pay`} className={buttonVariants()}>
            {t('payments.account.recordPayment')}
          </Link>
        )}
        {canRemind && Number(a.totalDues ?? 0) > 0 && (
          <SendReminderDialog
            flatId={flatId}
            flatLabel={a.flatLabel ?? ''}
            trigger={<Button variant="outline">{t('sendReminder.action')}</Button>}
          />
        )}
        {Number(a.totalDues ?? 0) > 0 && (
          <ReminderDialog account={a} trigger={<Button variant="outline">{t('reminder.action')}</Button>} />
        )}
        <Link href={`/bills?flatId=${flatId}`} className={buttonVariants({ variant: 'outline' })}>
          {t('payments.account.viewBills')}
        </Link>
      </div>
    </div>
  );
}
