'use client';

import {
  describeError,
  fieldErrorTexts,
  useAddChargeRate,
  useChargeHead,
  useDeleteChargeHead,
  useRemoveChargeRate,
  useSetChargeHeadActive,
  type ChargeHeadDetails,
} from '@hsp/shared/api';
import { addMonths, formatMonth, monthRange, rateText } from '@hsp/shared/format';
import { MAX_ACTIVE_HEADS, newRateSchema } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { SelectedFlatsSection } from '@/components/billing/SelectedFlatsSection';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextField } from '@/components/form/TextField';
import { DetailsList } from '@/components/list/DetailsList';
import { Badge } from '@/components/ui/badge';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';

/** S-21: one charge head with its rate history, selected flats and the actions (AC-5.6 to 5.8, 6.1 to 6.3, 7.1). */
export function ChargeHeadScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const head = useChargeHead(useHspClient(), id);
  if (head.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  if (!head.data) return <FormAlert>{t('billing.headForm.notFound')}</FormAlert>;
  return <HeadDetails head={head.data} />;
}

function HeadDetails({ head }: { head: ChargeHeadDetails }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const id = head.id ?? '';
  const setActive = useSetChargeHeadActive(client, id);
  const remove = useDeleteChargeHead(client);
  const [failure, setFailure] = useState<unknown>(null);
  const words = {
    residential: t('billing.residential'),
    commercial: t('billing.commercial'),
    perUnit: t('billing.perUnit'),
  };
  const report = (p: Promise<unknown>) => {
    setFailure(null);
    p.catch(setFailure);
  };
  const rows = [
    {
      key: 'method',
      label: t('billing.headForm.method'),
      value: head.method ? t(`billing.method.${head.method}`) : '',
    },
    {
      key: 'applies',
      label: t('billing.headForm.appliesTo'),
      value: head.appliesTo ? t(`billing.appliesTo.${head.appliesTo}`) : '',
    },
    { key: 'order', label: t('billing.headForm.displayOrder'), value: head.displayOrder ?? '' },
    { key: 'rate', label: t('billing.heads.columns.rate'), value: rateText(head.currentRate, words) },
    ...(head.description
      ? [{ key: 'description', label: t('billing.headForm.description'), value: head.description }]
      : []),
  ];

  return (
    <section className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center gap-3">
        <h1 className="text-2xl font-semibold" data-testid="head-name">
          {head.name}
        </h1>
        {head.active ? (
          <Badge>{t('billing.heads.active')}</Badge>
        ) : (
          <Badge variant="secondary">{t('billing.heads.inactive')}</Badge>
        )}
      </div>
      <BillingTabs />
      <Card>
        <CardContent className="pt-6">
          <DetailsList rows={rows} />
        </CardContent>
      </Card>
      <RateHistory head={head} words={words} />
      <NewRateForm head={head} />
      {head.appliesTo === 'SELECTED_FLATS' && <SelectedFlatsSection head={head} />}
      {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
      <p className="text-muted-foreground text-sm">
        {t('billing.head.activeCount', { count: head.activeHeadCount ?? 0, max: MAX_ACTIVE_HEADS })}
      </p>
      <div className="flex flex-wrap gap-3">
        <Link href={`/billing/heads/${id}/edit`} className={buttonVariants({ variant: 'outline' })}>
          {t('billing.head.edit')}
        </Link>
        {head.active ? (
          <ConfirmDialog
            trigger={<Button variant="outline">{t('billing.head.deactivate')}</Button>}
            title={t('billing.head.deactivateTitle', { name: head.name })}
            description={t('billing.head.deactivateText')}
            confirmLabel={t('billing.head.deactivate')}
            cancelLabel={t('common.cancel')}
            onConfirm={() => report(setActive.mutateAsync({ version: head.version ?? 0, active: false }))}
          />
        ) : (
          <Button
            variant="outline"
            onClick={() => report(setActive.mutateAsync({ version: head.version ?? 0, active: true }))}
          >
            {t('billing.head.activate')}
          </Button>
        )}
        <ConfirmDialog
          trigger={<Button variant="outline">{t('billing.head.delete')}</Button>}
          title={t('billing.head.deleteTitle', { name: head.name })}
          description={t('billing.head.deleteText')}
          confirmLabel={t('billing.head.deleteConfirm')}
          cancelLabel={t('common.cancel')}
          onConfirm={() =>
            report(remove.mutateAsync({ id, version: head.version ?? 0 }).then(() => router.push('/billing/heads')))
          }
        />
        <Link href="/billing/heads" className={buttonVariants({ variant: 'outline' })}>
          {t('billing.head.back')}
        </Link>
      </div>
    </section>
  );
}

function RateHistory({
  head,
  words,
}: {
  head: ChargeHeadDetails;
  words: { residential: string; commercial: string; perUnit: string };
}) {
  const { t } = useTranslation();
  const remove = useRemoveChargeRate(useHspClient(), head.id ?? '');
  const [failure, setFailure] = useState<unknown>(null);
  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-lg">{t('billing.head.history')}</CardTitle>
      </CardHeader>
      <CardContent className="flex flex-col gap-3">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>{t('billing.head.from')}</TableHead>
              <TableHead>{t('billing.heads.columns.rate')}</TableHead>
              <TableHead />
            </TableRow>
          </TableHeader>
          <TableBody>
            {(head.rates ?? []).map((r) => (
              <TableRow key={r.id}>
                <TableCell className="whitespace-nowrap">
                  {r.effectiveFrom ? formatMonth(r.effectiveFrom) : ''}
                </TableCell>
                <TableCell>{rateText(r, words)}</TableCell>
                <TableCell className="text-right">
                  {r.removable && (
                    <ConfirmDialog
                      trigger={
                        <Button variant="outline" size="sm">
                          {t('billing.head.remove')}
                        </Button>
                      }
                      title={t('billing.head.removeTitle', {
                        month: r.effectiveFrom ? formatMonth(r.effectiveFrom) : '',
                      })}
                      description={t('billing.head.removeText')}
                      confirmLabel={t('billing.head.removeConfirm')}
                      cancelLabel={t('common.cancel')}
                      onConfirm={() => {
                        setFailure(null);
                        remove.mutateAsync({ rateId: r.id ?? '', version: head.version ?? 0 }).catch(setFailure);
                      }}
                    />
                  )}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
        {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
      </CardContent>
    </Card>
  );
}

function NewRateForm({ head }: { head: ChargeHeadDetails }) {
  const { t } = useTranslation();
  const add = useAddChargeRate(useHspClient(), head.id ?? '');
  const [failure, setFailure] = useState<unknown>(null);
  const [saved, setSaved] = useState(false);
  const first = head.firstOpenMonth ?? '';
  const months = first ? monthRange(first, addMonths(first, 24)) : [];
  const method = head.method ?? 'FIXED_PER_FLAT';
  const form = useForm({
    resolver: zodResolver(newRateSchema),
    defaultValues: { method, effectiveFrom: first, residentialRate: '', commercialRate: '', unitRate: '' },
  });
  const errors = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);

  const submit = form.handleSubmit(async (v) => {
    setFailure(null);
    setSaved(false);
    const rate = {
      ...(v.residentialRate?.trim() ? { residentialRate: v.residentialRate.trim() } : {}),
      ...(v.commercialRate?.trim() ? { commercialRate: v.commercialRate.trim() } : {}),
      ...(v.unitRate?.trim() ? { unitRate: v.unitRate.trim() } : {}),
    };
    try {
      await add.mutateAsync({ ...rate, effectiveFrom: v.effectiveFrom, version: head.version ?? 0 });
      setSaved(true);
      form.reset({ method, effectiveFrom: first, residentialRate: '', commercialRate: '', unitRate: '' });
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      let any = false;
      for (const field of ['effectiveFrom', 'residentialRate', 'commercialRate', 'unitRate'] as const) {
        if (fields[field]) {
          form.setError(field, { message: fields[field] });
          any = true;
        }
      }
      if (!any) setFailure(error);
    }
  });

  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-lg">{t('billing.head.newRate')}</CardTitle>
      </CardHeader>
      <CardContent>
        <form onSubmit={submit} noValidate className="grid gap-4 sm:grid-cols-2">
          <FormField
            id="effectiveFrom"
            label={t('billing.head.newRateFrom')}
            hint={t('billing.head.newRateHint', { month: first ? formatMonth(first) : '' })}
            error={msg(errors.effectiveFrom?.message)}
          >
            {(p) => (
              <NativeSelect {...p} {...form.register('effectiveFrom')}>
                {months.map((m) => (
                  <option key={m} value={m}>
                    {formatMonth(m)}
                  </option>
                ))}
              </NativeSelect>
            )}
          </FormField>
          {method === 'PER_UNIT' ? (
            <TextField
              id="newUnitRate"
              label={t('billing.headForm.unitRate')}
              inputMode="decimal"
              error={msg(errors.unitRate?.message)}
              {...form.register('unitRate')}
            />
          ) : (
            <>
              <TextField
                id="newResidentialRate"
                label={t('billing.headForm.residentialRate')}
                inputMode="decimal"
                error={msg(errors.residentialRate?.message)}
                {...form.register('residentialRate')}
              />
              <TextField
                id="newCommercialRate"
                label={t('billing.headForm.commercialRate')}
                inputMode="decimal"
                error={msg(errors.commercialRate?.message)}
                {...form.register('commercialRate')}
              />
            </>
          )}
          <div className="flex flex-col gap-3 sm:col-span-2">
            {saved && <FormAlert tone="info">{t('billing.head.rateAdded')}</FormAlert>}
            {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
            <div>
              <Button type="submit" disabled={form.formState.isSubmitting}>
                {t('billing.head.addRate')}
              </Button>
            </div>
          </div>
        </form>
      </CardContent>
    </Card>
  );
}
