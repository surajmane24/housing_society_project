'use client';

import {
  describeError,
  fieldErrorTexts,
  useChargeHead,
  useCreateChargeHead,
  useUpdateChargeHead,
  type ChargeHeadCreate,
  type ChargeHeadDetails,
} from '@hsp/shared/api';
import { APPLIES_TO, CHARGE_METHODS, chargeHeadSchema, type ChargeHeadFormInput } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { BillingTabs } from '@/components/billing/BillingTabs';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextField } from '@/components/form/TextField';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

const FIELDS = [
  'name',
  'description',
  'method',
  'appliesTo',
  'displayOrder',
  'residentialRate',
  'commercialRate',
  'unitRate',
] as const;

const EMPTY: ChargeHeadFormInput = {
  name: '',
  description: '',
  method: 'FIXED_PER_FLAT',
  appliesTo: 'ALL_FLATS',
  displayOrder: '10',
  residentialRate: '',
  commercialRate: '',
  unitRate: '',
};

function toForm(h: ChargeHeadDetails): ChargeHeadFormInput {
  const rate = h.currentRate ?? h.nextRate;
  return {
    name: h.name ?? '',
    description: h.description ?? '',
    method: h.method ?? 'FIXED_PER_FLAT',
    appliesTo: h.appliesTo ?? 'ALL_FLATS',
    displayOrder: String(h.displayOrder ?? 10),
    residentialRate: rate?.residentialRate ?? '',
    commercialRate: rate?.commercialRate ?? '',
    unitRate: rate?.unitRate ?? '',
  };
}

/** S-21 form: add a charge head, or change the head `id` (AC-5.2 to 5.5, 5.8). */
export function ChargeHeadFormScreen({ id }: { id?: string }) {
  const { t } = useTranslation();
  const head = useChargeHead(useHspClient(), id ?? '');
  const editing = id !== undefined;
  if (editing && head.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  if (editing && !head.data) return <FormAlert>{t('billing.headForm.notFound')}</FormAlert>;
  return <HeadForm {...(head.data && editing ? { head: head.data } : {})} />;
}

function HeadForm({ head }: { head?: ChargeHeadDetails }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const create = useCreateChargeHead(client);
  const update = useUpdateChargeHead(client, head?.id ?? '');
  const [failure, setFailure] = useState<unknown>(null);
  const form = useForm<ChargeHeadFormInput>({
    resolver: zodResolver(chargeHeadSchema),
    defaultValues: head ? toForm(head) : EMPTY,
  });
  const errors = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);
  const method = form.watch('method');
  const appliesTo = form.watch('appliesTo');
  const methodChanged = head !== undefined && method !== head.method;
  const showRates = head === undefined || methodChanged;
  const usedOnBills = Boolean(head?.onBills);

  const submit = form.handleSubmit(async (v) => {
    setFailure(null);
    const rate = {
      ...(v.residentialRate?.trim() ? { residentialRate: v.residentialRate.trim() } : {}),
      ...(v.commercialRate?.trim() ? { commercialRate: v.commercialRate.trim() } : {}),
      ...(v.unitRate?.trim() ? { unitRate: v.unitRate.trim() } : {}),
    };
    const base = {
      name: v.name,
      method: v.method,
      appliesTo: v.appliesTo,
      displayOrder: Number(v.displayOrder),
      ...(v.description ? { description: v.description } : {}),
    };
    try {
      if (head) {
        await update.mutateAsync({
          ...base,
          version: head.version ?? 0,
          ...(methodChanged ? { rate } : {}),
        });
        router.push(`/billing/heads/${head.id}`);
      } else {
        const created = await create.mutateAsync({ ...base, rate } as ChargeHeadCreate);
        router.push(`/billing/heads/${created.id}`);
      }
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      let any = false;
      for (const field of FIELDS) {
        const text = fields[field] ?? fields[`rate.${field}`];
        if (text) {
          form.setError(field, { message: text });
          any = true;
        }
      }
      if (!any) setFailure(error);
    }
  });

  const chooseMethod = (value: string) => {
    form.setValue('method', value as ChargeHeadFormInput['method']);
    form.setValue('residentialRate', '');
    form.setValue('commercialRate', '');
    form.setValue('unitRate', '');
    if (value === 'PER_UNIT') form.setValue('appliesTo', 'SELECTED_FLATS');
  };

  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">
        {head ? t('billing.headForm.titleEdit') : t('billing.headForm.titleNew')}
      </h1>
      <BillingTabs />
      <form onSubmit={submit} noValidate className="flex flex-col gap-4">
        <Card>
          <CardContent className="grid gap-4 pt-6 sm:grid-cols-2">
            <TextField
              id="name"
              label={t('billing.headForm.name')}
              autoComplete="off"
              error={msg(errors.name?.message)}
              {...form.register('name')}
            />
            <TextField
              id="description"
              label={t('billing.headForm.description')}
              autoComplete="off"
              error={msg(errors.description?.message)}
              {...form.register('description')}
            />
            <FormField
              id="method"
              label={t('billing.headForm.method')}
              hint={usedOnBills ? t('billing.headForm.usedOnBills') : undefined}
              error={msg(errors.method?.message)}
            >
              {(p) => (
                <NativeSelect
                  {...p}
                  disabled={usedOnBills}
                  value={method}
                  onChange={(e) => chooseMethod(e.target.value)}
                >
                  {CHARGE_METHODS.map((m) => (
                    <option key={m} value={m}>
                      {t(`billing.method.${m}`)}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
            <FormField
              id="appliesTo"
              label={t('billing.headForm.appliesTo')}
              hint={appliesTo === 'RENTED_FLATS' ? t('billing.rentedHint') : undefined}
              error={msg(errors.appliesTo?.message)}
            >
              {(p) => (
                <NativeSelect {...p} {...form.register('appliesTo')}>
                  {APPLIES_TO.map((a) => (
                    <option key={a} value={a}>
                      {t(`billing.appliesTo.${a}`)}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
            <TextField
              id="displayOrder"
              label={t('billing.headForm.displayOrder')}
              hint={t('billing.headForm.displayOrderHint')}
              inputMode="numeric"
              error={msg(errors.displayOrder?.message)}
              {...form.register('displayOrder')}
            />
            {methodChanged && (
              <p className="text-muted-foreground text-sm sm:col-span-2">{t('billing.headForm.newMethodRate')}</p>
            )}
            {showRates &&
              (method === 'PER_UNIT' ? (
                <TextField
                  id="unitRate"
                  label={t('billing.headForm.unitRate')}
                  inputMode="decimal"
                  error={msg(errors.unitRate?.message)}
                  {...form.register('unitRate')}
                />
              ) : (
                <>
                  <TextField
                    id="residentialRate"
                    label={t('billing.headForm.residentialRate')}
                    hint={t('billing.headForm.rateHint')}
                    inputMode="decimal"
                    error={msg(errors.residentialRate?.message)}
                    {...form.register('residentialRate')}
                  />
                  <TextField
                    id="commercialRate"
                    label={t('billing.headForm.commercialRate')}
                    inputMode="decimal"
                    error={msg(errors.commercialRate?.message)}
                    {...form.register('commercialRate')}
                  />
                </>
              ))}
          </CardContent>
        </Card>
        {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
        <div className="flex flex-wrap gap-3">
          <Button type="submit" disabled={form.formState.isSubmitting}>
            {form.formState.isSubmitting ? t('billing.headForm.saving') : t('billing.headForm.save')}
          </Button>
          <Link
            href={head ? `/billing/heads/${head.id}` : '/billing/heads'}
            className={buttonVariants({ variant: 'outline' })}
          >
            {t('common.cancel')}
          </Link>
        </div>
      </form>
    </section>
  );
}
