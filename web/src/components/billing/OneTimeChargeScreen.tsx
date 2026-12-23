'use client';

import { ApiError, describeCancelChargeError, describeError, useCancelCharge, useCharge, useMe } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatDateOnly, formatDateTime, formatInr } from '@hsp/shared/format';
import { cancelChargeSchema } from '@hsp/shared/validation';
import Link from 'next/link';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { CancelBillsDialog } from '@/components/billing/CancelBillsDialog';
import { ChargeStatusBadge } from '@/components/billing/ChargeStatusBadge';
import { FormAlert } from '@/components/form/FormAlert';
import { DetailsList } from '@/components/list/DetailsList';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/** S-44: one one-time charge with its bills counted, "Show bills" and "Cancel whole charge" (F-006 AC-4.2, 5.3, 5.4). */
export function OneTimeChargeScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const charge = useCharge(client, id);
  const cancel = useCancelCharge(client, id);
  const canManage = Boolean(me && hasPermission(me.permissions, 'BILLING_MANAGE'));

  if (charge.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  const c = charge.data;
  if (!c) {
    return (
      <div className="flex flex-col gap-4">
        <BillingTabs />
        <FormAlert>
          {charge.error instanceof ApiError && charge.error.status === 404
            ? t('billing.charges.details.notFound')
            : describeError(charge.error, t)}
        </FormAlert>
      </div>
    );
  }
  const live = c.liveBills ?? 0;
  const date = (d: string | undefined) => (d ? formatDateOnly(d) : '');
  const row = (key: string, value: React.ReactNode, field = key) => ({
    key,
    label: t(`billing.charges.fields.${field}`),
    value,
    testId: `charge-${key}`,
  });
  const rows = [
    row('category', c.category ? t(`billing.chargeCategory.${c.category}`) : ''),
    row('status', <ChargeStatusBadge status={c.status} />),
    ...(c.description ? [row('description', c.description, 'descriptionShort')] : []),
    row('method', c.method ? t(`billing.charges.method.${c.method}`) : ''),
    row('rate', formatInr(c.rate ?? '0'), c.method === 'PER_SQFT' ? 'rate' : 'amount'),
    row('appliesTo', c.appliesTo ? t(`billing.appliesTo.${c.appliesTo}`) : ''),
    row('flats', c.flatCount ?? 0),
    row('chargeDate', date(c.chargeDate)),
    row('dueDate', date(c.dueDate)),
    row('total', formatInr(c.total ?? '0')),
    row('issuedBy', `${c.issuedByName ?? ''}${c.issuedAt ? `, ${formatDateTime(c.issuedAt)}` : ''}`),
    row('liveBills', live),
    row('cancelledBills', c.cancelledBills ?? 0),
    row('liveTotal', formatInr(c.liveTotal ?? '0')),
    row('outstanding', formatInr(c.outstanding ?? '0')),
  ];

  return (
    <section className="flex flex-col gap-4">
      <BillingTabs />
      <h1 className="text-2xl font-semibold [overflow-wrap:anywhere]" data-testid="charge-title">
        {c.title}
      </h1>
      {c.cancellation && (
        <FormAlert>
          <p className="font-medium">{t('billing.charges.details.cancelledTitle')}</p>
          <p>
            {t('billing.bill.cancelledReason')}: {c.cancellation.reason}
          </p>
          <p>
            {t('billing.bill.cancelledBy')}: {c.cancellation.cancelledByName}
            {c.cancellation.cancelledAt ? `, ${formatDateTime(c.cancellation.cancelledAt)}` : ''}
          </p>
        </FormAlert>
      )}
      <Card>
        <CardContent className="pt-6">
          <DetailsList rows={rows} />
        </CardContent>
      </Card>
      <div className="flex flex-wrap gap-3">
        <Link href={`/bills?chargeId=${id}`} className={buttonVariants()}>
          {t('billing.charges.details.showBills')}
        </Link>
        {canManage && live > 0 && (
          <CancelBillsDialog
            trigger={<Button variant="outline">{t('billing.charges.details.cancel')}</Button>}
            title={t('billing.charges.details.cancelTitle', { title: c.title })}
            text={t('billing.charges.details.cancelText', { count: live })}
            confirmLabel={t('billing.charges.details.cancelConfirm')}
            keepLabel={t('billing.charges.details.keep')}
            typed={{ label: t('billing.charges.details.typeCount'), schema: cancelChargeSchema(live) }}
            describe={(e) => describeCancelChargeError(e, t)}
            onConfirm={(reason) => cancel.mutateAsync({ reason, confirmLiveBills: live })}
          />
        )}
        <Link href="/billing/charges" className={buttonVariants({ variant: 'outline' })}>
          {t('billing.charges.details.back')}
        </Link>
      </div>
    </section>
  );
}
