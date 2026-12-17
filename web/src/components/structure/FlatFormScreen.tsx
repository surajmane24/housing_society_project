'use client';

import {
  ApiError,
  defaultUseFor,
  describeError,
  FLAT_TYPES,
  FLAT_USES,
  fieldErrorTexts,
  useCreateFlat,
  useFlat,
  useUpdateFlat,
  useWings,
  type FlatInput,
  type FlatType,
  type FlatUse,
} from '@hsp/shared/api';
import { flatSchema, type FlatFormInput } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextField } from '@/components/form/TextField';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

const EMPTY: FlatFormInput = {
  wingId: '',
  number: '',
  floor: '',
  type: 'TWO_BHK',
  use: 'RESIDENTIAL',
  area: '',
  shareCertificateNo: '',
  ownerLivesHere: true,
};
const FIELDS = ['wingId', 'number', 'floor', 'type', 'use', 'area', 'shareCertificateNo', 'ownerLivesHere'] as const;

/** S-12 form: add a flat, or change the flat `id` (AC-4.1 to 4.3). The use is filled from the type and can be changed. */
export function FlatFormScreen({ id }: { id?: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const wings = useWings(client, { size: 100, sort: 'code,asc' });
  const flat = useFlat(client, id ?? '', Boolean(id));
  const create = useCreateFlat(client);
  const update = useUpdateFlat(client, id ?? '');
  const [failure, setFailure] = useState<unknown>(null);
  const form = useForm<FlatFormInput>({ resolver: zodResolver(flatSchema), defaultValues: EMPTY });
  const errors = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);
  const loaded = flat.data;

  useEffect(() => {
    if (loaded) {
      form.reset({
        wingId: loaded.wing.id,
        number: loaded.number,
        floor: String(loaded.floor),
        type: loaded.type,
        use: loaded.use,
        area: loaded.area,
        shareCertificateNo: loaded.shareCertificateNo ?? '',
        ownerLivesHere: loaded.ownerLivesHere,
      });
    }
  }, [loaded, form]);

  if (id && flat.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  if (id && !loaded) {
    return (
      <FormAlert>
        {flat.error instanceof ApiError && flat.error.status === 404
          ? t('flats.notFound')
          : describeError(flat.error, t)}
      </FormAlert>
    );
  }

  const submit = form.handleSubmit(async (v) => {
    setFailure(null);
    const input: FlatInput = {
      wingId: v.wingId,
      number: v.number,
      floor: Number(v.floor),
      type: v.type as FlatType,
      use: v.use as FlatUse,
      area: v.area,
      ownerLivesHere: v.ownerLivesHere,
      ...(v.shareCertificateNo ? { shareCertificateNo: v.shareCertificateNo } : {}),
      ...(loaded ? { version: loaded.version } : {}),
    };
    try {
      const saved = id ? await update.mutateAsync(input) : await create.mutateAsync(input);
      router.push(`/flats/${saved.id}`);
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      for (const field of FIELDS) {
        if (fields[field]) form.setError(field, { message: fields[field] });
      }
      if (Object.keys(fields).length === 0) setFailure(error);
    }
  });

  const basis = loaded ? t(`structure.areaBasis.${loaded.areaBasis}`) : '';
  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">
        {loaded ? t('flats.form.editTitle', { label: loaded.label }) : t('flats.form.addTitle')}
      </h1>
      <Card>
        <CardContent>
          <form onSubmit={submit} noValidate className="grid gap-4 sm:grid-cols-2">
            <FormField id="wingId" label={t('flats.form.wing')} error={msg(errors.wingId?.message)}>
              {(p) => (
                <NativeSelect {...p} {...form.register('wingId')}>
                  <option value="">{t('flats.form.chooseWing')}</option>
                  {(wings.data?.items ?? []).map((w) => (
                    <option key={w.id} value={w.id}>
                      {w.code}
                      {w.name ? ` – ${w.name}` : ''}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
            <TextField
              id="number"
              label={t('flats.form.number')}
              hint={t('flats.form.numberHint')}
              autoComplete="off"
              error={msg(errors.number?.message)}
              {...form.register('number')}
            />
            <TextField
              id="floor"
              label={t('flats.form.floor')}
              hint={t('flats.form.floorHint')}
              inputMode="numeric"
              autoComplete="off"
              error={msg(errors.floor?.message)}
              {...form.register('floor')}
            />
            <FormField id="type" label={t('flats.form.type')} error={msg(errors.type?.message)}>
              {(p) => (
                <NativeSelect
                  {...p}
                  {...form.register('type', {
                    onChange: (e) => form.setValue('use', defaultUseFor(e.target.value as FlatType)),
                  })}
                >
                  {FLAT_TYPES.map((x) => (
                    <option key={x} value={x}>
                      {t(`structure.flatType.${x}`)}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
            <FormField id="use" label={t('flats.form.use')} error={msg(errors.use?.message)}>
              {(p) => (
                <NativeSelect {...p} {...form.register('use')}>
                  {FLAT_USES.map((x) => (
                    <option key={x} value={x}>
                      {t(`structure.flatUse.${x}`)}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
            <TextField
              id="area"
              label={t('flats.form.area')}
              hint={basis ? t('flats.form.areaHint', { basis }) : undefined}
              inputMode="decimal"
              autoComplete="off"
              error={msg(errors.area?.message)}
              {...form.register('area')}
            />
            <TextField
              id="shareCertificateNo"
              label={t('flats.form.shareCertificateNo')}
              autoComplete="off"
              error={msg(errors.shareCertificateNo?.message)}
              {...form.register('shareCertificateNo')}
            />
            <label className="flex items-center gap-2 self-end pb-2">
              <input type="checkbox" className="size-4" {...form.register('ownerLivesHere')} />
              {t('flats.form.ownerLivesHere')}
            </label>
            {failure !== null && (
              <div className="sm:col-span-2">
                <FormAlert>
                  {failure instanceof ApiError && failure.code === 'CONCURRENT_MODIFICATION'
                    ? t('flats.conflict')
                    : describeError(failure, t)}
                </FormAlert>
              </div>
            )}
            <div className="flex flex-wrap gap-3 sm:col-span-2">
              <Button type="submit" disabled={form.formState.isSubmitting}>
                {form.formState.isSubmitting ? t('flats.form.saving') : t('flats.form.save')}
              </Button>
              <Link href={id ? `/flats/${id}` : '/flats'} className={buttonVariants({ variant: 'outline' })}>
                {t('flats.form.cancel')}
              </Link>
            </div>
          </form>
        </CardContent>
      </Card>
    </section>
  );
}
