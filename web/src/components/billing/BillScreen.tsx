'use client';

import {
  ApiError,
  describeBillingError,
  describeError,
  useBill,
  useCancelBill,
  useMe,
  useMyBill,
  useWaiveLateFee,
} from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import {
  billHeading,
  billPaymentLabel,
  formatArea,
  formatDateOnly,
  formatDateTime,
  formatInr,
} from '@hsp/shared/format';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillLinesTable } from '@/components/billing/BillLinesTable';
import { BillStatusBadge } from '@/components/billing/BillStatusBadge';
import { CancelBillsDialog } from '@/components/billing/CancelBillsDialog';
import { LateFeeDetails } from '@/components/billing/LateFeeDetails';
import { DownloadPdfButton } from '@/components/documents/DownloadPdfButton';
import { FormAlert } from '@/components/form/FormAlert';
import { DetailsList } from '@/components/list/DetailsList';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/**
 * S-25: one bill as the committee sees it (`mode` "committee") or as a resident sees it ("mine"): letterhead, the bill facts,
 * the lines and total, the note (line breaks kept), and for a cancelled bill the reason, who and when (AC-12.2, 12.3, 13.3).
 * Print and Cancel sit inside `data-print-hide` so the printed page is only the bill.
 */
export function BillScreen({ id, mode = 'committee' }: { id: string; mode?: 'committee' | 'mine' }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const mine = mode === 'mine';
  const committeeBill = useBill(client, id, !mine);
  const myBill = useMyBill(client, id, mine);
  const query = mine ? myBill : committeeBill;
  const cancel = useCancelBill(client, id);
  const waive = useWaiveLateFee(client);
  const canSeeAccount = !mine && Boolean(me && hasPermission(me.permissions, 'DUES_VIEW'));
  const canCancel = !mine && Boolean(me && hasPermission(me.permissions, 'BILLING_MANAGE'));

  if (query.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  const b = query.data;
  if (!b) {
    return (
      <FormAlert>
        {query.error instanceof ApiError && query.error.status === 404
          ? t('billing.bill.notFound')
          : describeError(query.error, t)}
      </FormAlert>
    );
  }
  const s = b.society;
  const address = [s?.addressLine1, s?.addressLine2, s?.locality, [s?.city, s?.pinCode].filter(Boolean).join(' ')]
    .filter(Boolean)
    .join(', ');
  const oneTime = b.kind === 'ONE_TIME';
  const cancelled = b.status === 'CANCELLED';
  const canWaive = canCancel && !cancelled && (b.lines ?? []).some((l) => l.source === 'PENALTY') && !b.lateFeeWaiver;
  const elsewhere = b.lateFeesElsewhere ?? [];
  const rows = [
    { key: 'number', label: t('billing.bill.number'), value: b.billNumber, testId: 'bill-number' },
    ...(oneTime ? [{ key: 'title', label: t('billing.bill.head'), value: b.title, testId: 'bill-title' }] : []),
    {
      key: 'date',
      label: oneTime ? t('billing.bill.chargeDate') : t('billing.bill.date'),
      value: b.billDate ? formatDateOnly(b.billDate) : '',
    },
    { key: 'due', label: t('billing.bill.dueDate'), value: b.dueDate ? formatDateOnly(b.dueDate) : '' },
    { key: 'flat', label: t('billing.bill.flat'), value: b.flatLabel },
    {
      key: 'billedTo',
      label: t('billing.bill.billedTo'),
      value: (b.billedTo ?? []).length > 0 ? b.billedTo?.join(', ') : t('billing.ownerNotRecorded'),
    },
    { key: 'use', label: t('billing.bill.flatUse'), value: b.flatUse ? t(`structure.flatUse.${b.flatUse}`) : '' },
    {
      key: 'area',
      label: t('billing.bill.area'),
      value: `${b.area ? formatArea(b.area) : ''}${b.areaBasis ? ` (${t(`structure.areaBasis.${b.areaBasis}`)})` : ''}`,
    },
    { key: 'status', label: t('billing.bill.status'), value: <BillStatusBadge status={b.status} /> },
  ];

  return (
    <section className="flex flex-col gap-4">
      <header className="text-center" data-testid="bill-letterhead">
        <p className="text-xl font-semibold">{s?.name}</p>
        {address && <p className="text-muted-foreground text-sm">{address}</p>}
        {s?.registrationNo && (
          <p className="text-muted-foreground text-sm">{t('billing.bill.registration', { no: s.registrationNo })}</p>
        )}
      </header>
      <h1 className="text-center text-2xl font-semibold">{billHeading(t, b)}</h1>
      <Card>
        <CardContent className="pt-6">
          <DetailsList rows={rows} />
        </CardContent>
      </Card>
      <BillLinesTable lines={b.lines ?? []} total={b.total ?? '0'} />
      <LateFeeDetails bill={b} />
      {b.settlement && (
        <div data-testid="bill-settlement">
          <h2 className="text-lg font-semibold">{t('billing.settlement.settlement')}</h2>
          <p>
            {billPaymentLabel(t, b.settlement.paymentStatus, b.settlement.overdue)} ·{' '}
            {t('billing.settlement.outstanding', { amount: formatInr(b.settlement.outstanding ?? '0') })}
          </p>
          {(b.settlement.allocations ?? []).length === 0 && !b.settlement.earlierPayments && (
            <p className="text-muted-foreground text-sm">{t('billing.settlement.none')}</p>
          )}
          {(b.settlement.allocations ?? []).map((a) => (
            <p key={`${a.paymentId ?? 'advance'}-${a.receivedOn}`} className="text-sm">
              {a.source === 'PAYMENT' ? (
                <>
                  {t('billing.settlement.paidBy', {
                    number: a.receiptNumber,
                    date: a.receivedOn ? formatDateOnly(a.receivedOn) : '',
                    amount: formatInr(a.amount ?? '0'),
                  })}{' '}
                  {a.paymentId && (
                    <Link
                      href={mine ? `/my-payments/${a.paymentId}` : `/payments/${a.paymentId}`}
                      className="underline-offset-4 hover:underline"
                    >
                      {a.receiptNumber}
                    </Link>
                  )}
                </>
              ) : (
                t('billing.settlement.fromAdvance', {
                  date: a.receivedOn ? formatDateOnly(a.receivedOn) : '',
                  amount: formatInr(a.amount ?? '0'),
                })
              )}
            </p>
          ))}
          {b.settlement.earlierPayments && (
            <p className="text-sm">
              {t('billing.settlement.sum', { amount: formatInr(b.settlement.earlierPayments) })}
            </p>
          )}
        </div>
      )}
      {b.description && (
        <div>
          <h2 className="text-muted-foreground text-sm">{t('billing.bill.description')}</h2>
          <p className="[overflow-wrap:anywhere]" data-testid="bill-description">
            {b.description}
          </p>
        </div>
      )}
      {b.note && (
        <div>
          <h2 className="text-muted-foreground text-sm">{t('billing.bill.note')}</h2>
          <p className="whitespace-pre-line [overflow-wrap:anywhere]" data-testid="bill-note">
            {b.note}
          </p>
        </div>
      )}
      {cancelled && (
        <FormAlert>
          <p className="font-medium">{t('billing.bill.cancelledTitle')}</p>
          <p>
            {t('billing.bill.cancelledReason')}: {b.cancelReason}
          </p>
          <p>
            {t('billing.bill.cancelledBy')}: {b.cancelledByName}
            {b.cancelledAt ? `, ${formatDateTime(b.cancelledAt)}` : ''}
          </p>
        </FormAlert>
      )}
      <div className="flex flex-wrap gap-3" data-print-hide>
        <Button onClick={() => window.print()}>{t('billing.bill.print')}</Button>
        {canCancel && !cancelled && (
          <CancelBillsDialog
            trigger={<Button variant="outline">{t('billing.bill.cancel')}</Button>}
            title={t('billing.bill.cancelTitle', { number: b.billNumber })}
            text={oneTime ? t('billing.bill.cancelTextOneTime') : t('billing.bill.cancelText')}
            extra={
              elsewhere.length > 0 ? (
                <p className="text-sm" data-testid="late-fee-elsewhere">
                  {t('billing.bill.elsewhere', {
                    list: elsewhere.map((e) => `${e.billNumber} (${formatInr(e.amount ?? '0')})`).join(', '),
                  })}
                </p>
              ) : undefined
            }
            confirmLabel={t('billing.bill.cancelConfirm')}
            describe={(e) => describeBillingError(e, t)}
            onConfirm={(reason) => cancel.mutateAsync({ reason, version: b.version ?? 0 })}
          />
        )}
        {canWaive && (
          <CancelBillsDialog
            trigger={<Button variant="outline">{t('billing.bill.waive')}</Button>}
            title={t('billing.bill.waiveTitle', { number: b.billNumber })}
            text={t('billing.bill.waiveText')}
            confirmLabel={t('billing.bill.waiveConfirm')}
            describe={(e) => describeBillingError(e, t)}
            onConfirm={(reason) => waive.mutateAsync({ billId: id, reason })}
          />
        )}
        {canSeeAccount && b.flatId && (
          <Link href={`/dues/${b.flatId}`} className={buttonVariants({ variant: 'outline' })}>
            {t('billing.settlement.account')}
          </Link>
        )}
        {!mine && b.oneTimeChargeId && (
          <Link href={`/billing/charges/${b.oneTimeChargeId}`} className={buttonVariants({ variant: 'outline' })}>
            {t('billing.bill.openCharge')}
          </Link>
        )}
        <DownloadPdfButton kind="bill" id={id} mine={mine} />
        <Link href={mine ? '/my-bills' : '/bills'} className={buttonVariants({ variant: 'outline' })}>
          {mine ? t('billing.myBills.back') : t('billing.bill.back')}
        </Link>
      </div>
    </section>
  );
}
