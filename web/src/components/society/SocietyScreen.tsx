'use client';

import {
  AREA_BASES,
  describeError,
  fieldErrorTexts,
  INDIAN_STATES,
  useMe,
  useSaveSociety,
  useSociety,
  type SocietyProfile,
  type SocietyProfileInput,
  describeFailedRead,
} from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatDate } from '@hsp/shared/format';
import { societySchema, type SocietyFormInput } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextField } from '@/components/form/TextField';
import { DetailsList } from '@/components/list/DetailsList';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';

const FIELDS = [
  'name',
  'registrationNo',
  'registrationDate',
  'addressLine1',
  'addressLine2',
  'locality',
  'city',
  'stateCode',
  'pinCode',
  'email',
  'phone',
  'pan',
  'gstin',
  'areaBasis',
] as const;

function toForm(p: SocietyProfile): SocietyFormInput {
  return {
    name: p.name,
    registrationNo: p.registrationNo ?? '',
    registrationDate: p.registrationDate ?? '',
    addressLine1: p.addressLine1 ?? '',
    addressLine2: p.addressLine2 ?? '',
    locality: p.locality ?? '',
    city: p.city ?? '',
    stateCode: p.stateCode ?? '',
    pinCode: p.pinCode ?? '',
    email: p.email ?? '',
    phone: p.phone ?? '',
    pan: p.pan ?? '',
    gstin: p.gstin ?? '',
    areaBasis: p.areaBasis,
  };
}

/** S-10: the society profile (AC-2.1 to 2.3). Everybody who may see it reads it; a Society Admin edits it. */
export function SocietyScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const society = useSociety(client);
  const [editing, setEditing] = useState(false);
  const [saved, setSaved] = useState(false);
  const canEdit = Boolean(me && hasPermission(me.permissions, 'SOCIETY_EDIT'));
  const canSeeTax = Boolean(me && hasPermission(me.permissions, 'SOCIETY_VIEW_TAX'));

  if (society.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  if (!society.data) return <FormAlert>{describeFailedRead(society.error, t, t('society.loadFailed'))}</FormAlert>;
  const profile = society.data;
  const stateName = INDIAN_STATES.find((s) => s.code === profile.stateCode)?.name;
  const given = (v?: string) => v || t('structure.notGiven');

  if (editing && canEdit) {
    return (
      <SocietyForm
        profile={profile}
        onDone={(wasSaved) => {
          setEditing(false);
          setSaved(wasSaved);
        }}
      />
    );
  }

  const rows = [
    { key: 'name', label: t('society.fields.name'), value: profile.name, testId: 'society-profile-name' },
    { key: 'registrationNo', label: t('society.fields.registrationNo'), value: given(profile.registrationNo) },
    {
      key: 'registrationDate',
      label: t('society.fields.registrationDate'),
      value: profile.registrationDate ? formatDate(profile.registrationDate) : t('structure.notGiven'),
    },
    {
      key: 'address',
      label: t('society.sectionAddress'),
      value: given(
        [profile.addressLine1, profile.addressLine2, profile.locality, profile.city, stateName, profile.pinCode]
          .filter(Boolean)
          .join(', '),
      ),
    },
    { key: 'email', label: t('society.fields.email'), value: given(profile.email) },
    { key: 'phone', label: t('society.fields.phone'), value: given(profile.phone) },
    ...(canSeeTax
      ? [
          { key: 'pan', label: t('society.fields.pan'), value: given(profile.pan) },
          { key: 'gstin', label: t('society.fields.gstin'), value: given(profile.gstin) },
        ]
      : []),
    { key: 'areaBasis', label: t('society.fields.areaBasis'), value: t(`structure.areaBasis.${profile.areaBasis}`) },
  ];

  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t('society.title')}</h1>
      {!profile.profileComplete && <FormAlert tone="info">{t('society.incomplete')}</FormAlert>}
      {saved && <FormAlert tone="info">{t('society.saved')}</FormAlert>}
      <Card>
        <CardContent>
          <DetailsList rows={rows} />
        </CardContent>
      </Card>
      {canEdit && (
        <div>
          <Button
            variant="outline"
            onClick={() => {
              setSaved(false);
              setEditing(true);
            }}
          >
            {t('society.edit')}
          </Button>
        </div>
      )}
    </section>
  );
}

function SocietyForm({ profile, onDone }: { profile: SocietyProfile; onDone: (saved: boolean) => void }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const save = useSaveSociety(client);
  const [failure, setFailure] = useState<unknown>(null);
  const canSeeTax = Boolean(me && hasPermission(me.permissions, 'SOCIETY_VIEW_TAX'));
  const form = useForm<SocietyFormInput>({ resolver: zodResolver(societySchema), defaultValues: toForm(profile) });
  const errors = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);

  const submit = form.handleSubmit(async (v) => {
    setFailure(null);
    const input: SocietyProfileInput = {
      name: v.name,
      addressLine1: v.addressLine1,
      city: v.city,
      stateCode: v.stateCode,
      pinCode: v.pinCode,
      areaBasis: v.areaBasis as SocietyProfileInput['areaBasis'],
      version: profile.version,
      ...(v.registrationNo ? { registrationNo: v.registrationNo } : {}),
      ...(v.registrationDate ? { registrationDate: v.registrationDate } : {}),
      ...(v.addressLine2 ? { addressLine2: v.addressLine2 } : {}),
      ...(v.locality ? { locality: v.locality } : {}),
      ...(v.email ? { email: v.email } : {}),
      ...(v.phone ? { phone: v.phone } : {}),
      ...(v.pan ? { pan: v.pan } : {}),
      ...(v.gstin ? { gstin: v.gstin } : {}),
    };
    try {
      await save.mutateAsync(input);
      onDone(true);
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      for (const field of FIELDS) {
        if (fields[field]) form.setError(field, { message: fields[field] });
      }
      if (Object.keys(fields).length === 0) setFailure(error);
    }
  });

  const text = (id: (typeof FIELDS)[number], extra: Record<string, unknown> = {}) => (
    <TextField
      id={id}
      label={t(`society.fields.${id}`)}
      autoComplete="off"
      error={msg(errors[id]?.message)}
      {...extra}
      {...form.register(id)}
    />
  );

  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t('society.edit')}</h1>
      <form onSubmit={submit} noValidate className="flex flex-col gap-4">
        <Card>
          <CardHeader>
            <CardTitle className="text-lg">{t('society.sectionBasic')}</CardTitle>
          </CardHeader>
          <CardContent className="grid gap-4 sm:grid-cols-2">
            {text('name')}
            {text('registrationNo')}
            {text('registrationDate', { type: 'date' })}
            <FormField
              id="areaBasis"
              label={t('society.fields.areaBasis')}
              hint={t('society.hints.areaBasis')}
              error={msg(errors.areaBasis?.message)}
            >
              {(p) => (
                <NativeSelect {...p} {...form.register('areaBasis')}>
                  {AREA_BASES.map((a) => (
                    <option key={a} value={a}>
                      {t(`structure.areaBasis.${a}`)}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-lg">{t('society.sectionAddress')}</CardTitle>
          </CardHeader>
          <CardContent className="grid gap-4 sm:grid-cols-2">
            {text('addressLine1')}
            {text('addressLine2')}
            {text('locality')}
            {text('city')}
            <FormField id="stateCode" label={t('society.fields.state')} error={msg(errors.stateCode?.message)}>
              {(p) => (
                <NativeSelect {...p} {...form.register('stateCode')}>
                  <option value="">{t('society.choose')}</option>
                  {INDIAN_STATES.map((s) => (
                    <option key={s.code} value={s.code}>
                      {s.name}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>
            {text('pinCode', { inputMode: 'numeric' })}
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-lg">{t('society.sectionContact')}</CardTitle>
          </CardHeader>
          <CardContent className="grid gap-4 sm:grid-cols-2">
            {text('email', { type: 'email' })}
            {text('phone', { inputMode: 'tel' })}
          </CardContent>
        </Card>
        {canSeeTax && (
          <Card>
            <CardHeader>
              <CardTitle className="text-lg">{t('society.sectionTax')}</CardTitle>
            </CardHeader>
            <CardContent className="grid gap-4 sm:grid-cols-2">
              {text('pan')}
              {text('gstin')}
            </CardContent>
          </Card>
        )}
        {failure !== null && <FormAlert>{describeError(failure, t)}</FormAlert>}
        <div className="flex flex-wrap gap-3">
          <Button type="submit" disabled={form.formState.isSubmitting}>
            {form.formState.isSubmitting ? t('society.saving') : t('society.save')}
          </Button>
          <Button type="button" variant="outline" onClick={() => onDone(false)}>
            {t('society.cancel')}
          </Button>
        </div>
      </form>
    </section>
  );
}
