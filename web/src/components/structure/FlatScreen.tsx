'use client';

import { ApiError, describeError, useDeleteFlat, useFlat, useMe } from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatArea } from '@hsp/shared/format';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { FormAlert } from '@/components/form/FormAlert';
import { HouseholdsSection } from '@/components/households/HouseholdsSection';
import { DetailsList } from '@/components/list/DetailsList';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/** S-13: one flat with its data, its households and the history (F-003 US-5 to US-8). */
export function FlatScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const me = useMe(client).data;
  const flat = useFlat(client, id);
  const remove = useDeleteFlat(client);
  const [failure, setFailure] = useState<unknown>(null);
  const canEdit = Boolean(me && hasPermission(me.permissions, 'FLATS_EDIT'));
  const canManage = Boolean(me && hasPermission(me.permissions, 'RESIDENTS_MANAGE'));
  const canSeeBills = Boolean(me && hasPermission(me.permissions, 'BILLS_VIEW'));
  const canSeeAccount = Boolean(me && hasPermission(me.permissions, 'DUES_VIEW'));

  if (flat.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  const f = flat.data;
  if (!f) {
    return (
      <FormAlert>
        {flat.error instanceof ApiError && flat.error.status === 404
          ? t('flats.notFound')
          : describeError(flat.error, t)}
      </FormAlert>
    );
  }
  const yesNo = (b: boolean) => (b ? t('flats.details.yes') : t('flats.details.no'));
  const rows = [
    {
      key: 'wing',
      label: t('flats.details.wing'),
      value: f.wing.name ? `${f.wing.code} – ${f.wing.name}` : f.wing.code,
    },
    { key: 'number', label: t('flats.details.number'), value: f.number },
    { key: 'floor', label: t('flats.details.floor'), value: f.floor },
    { key: 'type', label: t('flats.details.type'), value: t(`structure.flatType.${f.type}`) },
    { key: 'use', label: t('flats.details.use'), value: t(`structure.flatUse.${f.use}`) },
    { key: 'area', label: t('flats.details.area'), value: formatArea(f.area), testId: 'flat-area' },
    { key: 'basis', label: t('flats.details.areaBasis'), value: t(`structure.areaBasis.${f.areaBasis}`) },
    {
      key: 'share',
      label: t('flats.details.shareCertificateNo'),
      value: f.shareCertificateNo ?? t('structure.notGiven'),
    },
    { key: 'owner', label: t('flats.details.ownerLivesHere'), value: yesNo(f.ownerLivesHere) },
    { key: 'occupancy', label: t('flats.details.occupancy'), value: t(`structure.occupancy.${f.occupancy}`) },
  ];

  const run = () => {
    setFailure(null);
    remove.mutateAsync({ id: f.id, version: f.version }).then(() => router.push('/flats'), setFailure);
  };

  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold" data-testid="flat-label">
        {t('flats.details.title', { label: f.label })}
      </h1>
      <Card>
        <CardContent>
          <DetailsList rows={rows} />
        </CardContent>
      </Card>
      <HouseholdsSection flat={f} canManage={canManage} />
      {failure !== null && (
        <FormAlert>
          {failure instanceof ApiError && failure.code === 'FLAT_HAS_HISTORY'
            ? t('flats.deleteHasHistory')
            : describeError(failure, t)}
        </FormAlert>
      )}
      <div className="flex flex-wrap gap-3">
        {canEdit && (
          <Link href={`/flats/${f.id}/edit`} className={buttonVariants({ variant: 'outline' })}>
            {t('flats.details.edit')}
          </Link>
        )}
        {canEdit && (
          <ConfirmDialog
            trigger={<Button variant="outline">{t('flats.details.delete')}</Button>}
            title={t('flats.deleteTitle', { label: f.label })}
            description={t('flats.deleteText')}
            confirmLabel={t('flats.deleteConfirm')}
            cancelLabel={t('common.cancel')}
            onConfirm={run}
          />
        )}
        {canSeeBills && (
          <Link href={`/bills?flatId=${f.id}`} className={buttonVariants({ variant: 'outline' })}>
            {t('flats.details.bills')}
          </Link>
        )}
        {canSeeAccount && (
          <Link href={`/dues/${f.id}`} className={buttonVariants({ variant: 'outline' })}>
            {t('flats.details.account')}
          </Link>
        )}
        <Link href="/flats" className={buttonVariants({ variant: 'outline' })}>
          {t('flats.details.back')}
        </Link>
      </div>
    </section>
  );
}
