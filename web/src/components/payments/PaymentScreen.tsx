'use client';

import {
  ApiError,
  describeBillingError,
  describeError,
  useMe,
  useMyPayment,
  usePayment,
  usePaymentOrigin,
  useReversePayment,
} from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { dueLabel, formatDateOnly, formatDateTime, formatInr } from '@hsp/shared/format';
import { REVERSAL_KINDS } from '@hsp/shared/validation';
import Link from 'next/link';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { CancelBillsDialog } from '@/components/billing/CancelBillsDialog';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { DetailsList } from '@/components/list/DetailsList';
import { AllocationList } from '@/components/payments/AllocationList';
import { DownloadPdfButton } from '@/components/documents/DownloadPdfButton';
import { WholeDates } from '@/components/text/PlainText';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/**
 * S-31: one payment (receipt). Two lists that must not be mixed up: "On this receipt" (what the money paid when it was recorded; never
 * changes) and "Where the money is now" (what it pays today; changes when a payment is reversed or a bill cancelled). A payment is
 * never edited; "Reverse" needs a kind, a reason and the version the page saw (AC-3.3, 5.1 to 5.5, 6.3).
 */
export function PaymentScreen({ id, scope = 'all' }: { id: string; scope?: 'all' | 'own' }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const own = scope === 'own';
  const committeeQuery = usePayment(client, id, !own);
  const ownQuery = useMyPayment(client, id, own);
  const query = own ? ownQuery : committeeQuery;
  const reverse = useReversePayment(client);
  const [kind, setKind] = useState<(typeof REVERSAL_KINDS)[number]>('PAYMENT_FAILED');
  const canReverse = scope === 'all' && Boolean(me && hasPermission(me.permissions, 'PAYMENTS_MANAGE'));
  const canSeeAccount = scope === 'all' && Boolean(me && hasPermission(me.permissions, 'DUES_VIEW'));

  // where it came from is a help, not a part of the payment: nothing is shown while it is not known (F-012.1 AC-7.7)
  const origin = usePaymentOrigin(client, id, canReverse).data;

  if (query.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  const p = query.data;
  if (!p) {
    return (
      <FormAlert>
        {query.error instanceof ApiError && query.error.status === 404
          ? t('payments.details.loadFailed')
          : describeError(query.error, t)}
      </FormAlert>
    );
  }
  const reversed = p.status === 'REVERSED';
  const rows = [
    { key: 'flat', label: t('payments.details.flat'), value: p.flatLabel },
    { key: 'amount', label: t('payments.details.amount'), value: formatInr(p.amount ?? '0'), testId: 'payment-amount' },
    { key: 'mode', label: t('payments.details.mode'), value: p.mode ? t(`payments.mode.${p.mode}`) : '' },
    {
      key: 'receivedOn',
      label: t('payments.details.receivedOn'),
      value: p.receivedOn ? formatDateOnly(p.receivedOn) : '',
    },
    {
      key: 'receiptDate',
      label: t('payments.details.receiptDate'),
      value: p.receiptDate ? formatDateOnly(p.receiptDate) : '',
    },
    ...(p.reference ? [{ key: 'reference', label: t('payments.details.reference'), value: p.reference }] : []),
    ...(p.chequeNumber ? [{ key: 'cn', label: t('payments.details.chequeNumber'), value: p.chequeNumber }] : []),
    ...(p.chequeDate
      ? [{ key: 'cd', label: t('payments.details.chequeDate'), value: formatDateOnly(p.chequeDate) }]
      : []),
    ...(p.bankName ? [{ key: 'bank', label: t('payments.details.bank'), value: p.bankName }] : []),
    { key: 'from', label: t('payments.details.receivedFrom'), value: p.receivedFrom },
    ...(p.remark ? [{ key: 'remark', label: t('payments.details.remark'), value: p.remark }] : []),
    {
      key: 'status',
      label: t('payments.details.status'),
      value: p.status ? t(`payments.status.${p.status}`) : '',
      testId: 'payment-status',
    },
  ];
  const opened = (p.receiptAllocations ?? [])
    .filter((a) => a.kind !== 'ADVANCE')
    .map((a) =>
      dueLabel(
        a,
        (date) => t('payments.account.dueBefore', { date }),
        t('payments.account.advanceLabel'),
        t('payments.account.otherLabel'),
      ),
    )
    .join(', ');

  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold" data-testid="receipt-title">
        {t('payments.details.title', { number: p.receiptNumber })}
      </h1>
      {reversed && p.reversal && (
        <FormAlert>
          <p className="font-medium">
            {t('payments.details.reversed', {
              date: p.reversal.reversedAt ? formatDateTime(p.reversal.reversedAt) : '',
              name: p.reversal.reversedByName ?? '',
            })}
          </p>
          <p>{p.reversal.kind ? t(`payments.details.reversedKind.${p.reversal.kind}`) : ''}</p>
          <p>{t('payments.details.reversedReason', { reason: p.reversal.reason })}</p>
        </FormAlert>
      )}
      <Card>
        <CardContent className="pt-6">
          <DetailsList rows={rows} />
          {origin && (
            <p className="mt-4 text-sm" data-testid="payment-origin">
              <Link href={`/bank-statements/${origin.statementId}`} className="underline underline-offset-4">
                <WholeDates
                  text={t('statements.origin', {
                    account: t('statements.accountName', { name: origin.bankAccountName, last4: origin.last4 }),
                    date: formatDateOnly(origin.date),
                  })}
                />
              </Link>
            </p>
          )}
          {p.recordedByName && p.recordedAt && (
            <p className="text-muted-foreground mt-4 text-sm">
              {t('payments.details.recordedBy', { name: p.recordedByName, date: formatDateTime(p.recordedAt) })}
            </p>
          )}
        </CardContent>
      </Card>
      <div>
        <h2 className="text-lg font-semibold">{t('payments.details.receiptAllocations')}</h2>
        <p className="text-muted-foreground mb-2 text-sm">{t('payments.details.receiptAllocationsHint')}</p>
        <AllocationList rows={p.receiptAllocations ?? []} testId="receipt-allocations" showAfter={false} />
      </div>
      {!own && (
        <div>
          <h2 className="text-lg font-semibold">{t('payments.details.currentUse')}</h2>
          <p className="text-muted-foreground mb-2 text-sm">{t('payments.details.currentUseHint')}</p>
          {(p.currentUse ?? []).length === 0 ? (
            <p data-testid="current-use-empty">{t('payments.details.nothingNow')}</p>
          ) : (
            <AllocationList rows={p.currentUse ?? []} testId="current-use" showAfter={false} />
          )}
        </div>
      )}
      <div className="flex flex-wrap gap-3" data-print-hide>
        <DownloadPdfButton kind="receipt" id={id} mine={own} />
        {canReverse && !reversed && (
          <CancelBillsDialog
            trigger={<Button variant="outline">{t('payments.details.reverse')}</Button>}
            title={t('payments.details.reverseTitle', { number: p.receiptNumber })}
            text={t('payments.details.reverseText')}
            confirmLabel={t('payments.details.reverseConfirm')}
            describe={(e) => describeBillingError(e, t)}
            extra={
              <>
                {opened && <p className="text-sm">{t('payments.details.affects', { list: opened })}</p>}
                <FormField id="reverse-kind" label={t('payments.details.reverseKind')}>
                  {(props) => (
                    <NativeSelect {...props} value={kind} onChange={(e) => setKind(e.target.value as typeof kind)}>
                      {REVERSAL_KINDS.map((k) => (
                        <option key={k} value={k}>
                          {t(`payments.details.reversedKind.${k}`)}
                        </option>
                      ))}
                    </NativeSelect>
                  )}
                </FormField>
              </>
            }
            onConfirm={(reason) => reverse.mutateAsync({ id, input: { kind, reason, version: p.version ?? 0 } })}
          />
        )}
        {canSeeAccount && p.flatId && (
          <Link href={`/dues/${p.flatId}`} className={buttonVariants({ variant: 'outline' })}>
            {t('payments.form.backToAccount')}
          </Link>
        )}
        <Link href={scope === 'own' ? '/my-dues' : '/payments'} className={buttonVariants({ variant: 'outline' })}>
          {scope === 'own' ? t('myDues.back') : t('billing.bill.back')}
        </Link>
      </div>
    </section>
  );
}
