import {
  AREA_BASES,
  INDIAN_STATES,
  describeError,
  fieldErrorTexts,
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
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { Button } from '@/components/form/Button';
import { ChoiceField } from '@/components/form/ChoiceField';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { AppScreen } from '@/components/layout/AppScreen';
import { DetailsList } from '@/components/list/DetailsList';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

type Field = keyof SocietyFormInput;
const FIELDS: Field[] = [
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
];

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

/** S-10: the society profile (AC-2.1 to 2.3): read by everybody who may see it, changed by a Society Admin. */
export function SocietyScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const society = useSociety(client);
  const [editing, setEditing] = useState(false);
  const [saved, setSaved] = useState(false);
  const canEdit = Boolean(me && hasPermission(me.permissions, 'SOCIETY_EDIT'));
  const canSeeTax = Boolean(me && hasPermission(me.permissions, 'SOCIETY_VIEW_TAX'));

  if (society.isPending) {
    return (
      <AppScreen>
        <Text style={styles.muted}>{t('common.loading')}</Text>
      </AppScreen>
    );
  }
  if (!society.data) {
    return (
      <AppScreen>
        <FormAlert>{describeFailedRead(society.error, t, t('society.loadFailed'))}</FormAlert>
      </AppScreen>
    );
  }
  const p = society.data;
  if (editing && canEdit) {
    return (
      <SocietyForm
        profile={p}
        canSeeTax={canSeeTax}
        onDone={(wasSaved) => {
          setEditing(false);
          setSaved(wasSaved);
        }}
      />
    );
  }
  const given = (v?: string) => v || t('structure.notGiven');
  const stateName = INDIAN_STATES.find((s) => s.code === p.stateCode)?.name;
  const rows = [
    { key: 'name', label: t('society.fields.name'), value: p.name },
    { key: 'registrationNo', label: t('society.fields.registrationNo'), value: given(p.registrationNo) },
    {
      key: 'registrationDate',
      label: t('society.fields.registrationDate'),
      value: p.registrationDate ? formatDate(p.registrationDate) : t('structure.notGiven'),
    },
    {
      key: 'address',
      label: t('society.sectionAddress'),
      value: given(
        [p.addressLine1, p.addressLine2, p.locality, p.city, stateName, p.pinCode].filter(Boolean).join(', '),
      ),
    },
    { key: 'email', label: t('society.fields.email'), value: given(p.email) },
    { key: 'phone', label: t('society.fields.phone'), value: given(p.phone) },
    ...(canSeeTax
      ? [
          { key: 'pan', label: t('society.fields.pan'), value: given(p.pan) },
          { key: 'gstin', label: t('society.fields.gstin'), value: given(p.gstin) },
        ]
      : []),
    { key: 'areaBasis', label: t('society.fields.areaBasis'), value: t(`structure.areaBasis.${p.areaBasis}`) },
  ];
  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header">
        {t('society.title')}
      </Text>
      {!p.profileComplete ? <FormAlert tone="info">{t('society.incomplete')}</FormAlert> : null}
      {saved ? <FormAlert tone="info">{t('society.saved')}</FormAlert> : null}
      <DetailsList rows={rows} />
      {canEdit ? (
        <Button
          testID="society-edit"
          variant="outline"
          label={t('society.edit')}
          onPress={() => {
            setSaved(false);
            setEditing(true);
          }}
        />
      ) : null}
    </AppScreen>
  );
}

function SocietyForm({
  profile,
  canSeeTax,
  onDone,
}: {
  profile: SocietyProfile;
  canSeeTax: boolean;
  onDone: (saved: boolean) => void;
}) {
  const { t } = useTranslation();
  const client = useHspClient();
  const save = useSaveSociety(client);
  const [failure, setFailure] = useState<unknown>(null);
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

  const text = (name: Field, extra: Record<string, unknown> = {}) => (
    <Controller
      control={form.control}
      name={name}
      render={({ field }) => (
        <TextField
          testID={`society-${name}`}
          label={t(`society.fields.${name}`)}
          value={String(field.value)}
          onChangeText={field.onChange}
          error={msg(errors[name]?.message)}
          {...extra}
        />
      )}
    />
  );

  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header">
        {t('society.edit')}
      </Text>
      {text('name')}
      {text('registrationNo')}
      {text('registrationDate', { placeholder: 'YYYY-MM-DD', keyboardType: 'numbers-and-punctuation' })}
      <Controller
        control={form.control}
        name="areaBasis"
        render={({ field }) => (
          <ChoiceField
            testID="society-areaBasis"
            label={t('society.fields.areaBasis')}
            options={AREA_BASES.map((a) => ({ value: a, label: t(`structure.areaBasis.${a}`) }))}
            value={String(field.value)}
            onChange={field.onChange}
            error={msg(errors.areaBasis?.message)}
            changeLabel={t('common.change')}
            chooseLabel={t('society.choose')}
          />
        )}
      />
      {text('addressLine1')}
      {text('addressLine2')}
      {text('locality')}
      {text('city')}
      <Controller
        control={form.control}
        name="stateCode"
        render={({ field }) => (
          <ChoiceField
            testID="society-stateCode"
            label={t('society.fields.state')}
            options={INDIAN_STATES.map((s) => ({ value: s.code, label: s.name }))}
            value={String(field.value)}
            onChange={field.onChange}
            error={msg(errors.stateCode?.message)}
            changeLabel={t('common.change')}
            chooseLabel={t('society.choose')}
          />
        )}
      />
      {text('pinCode', { keyboardType: 'number-pad' })}
      {text('email', { keyboardType: 'email-address', autoCapitalize: 'none' })}
      {text('phone', { keyboardType: 'phone-pad' })}
      {canSeeTax ? text('pan', { autoCapitalize: 'characters' }) : null}
      {canSeeTax ? text('gstin', { autoCapitalize: 'characters' }) : null}
      {failure !== null ? <FormAlert>{describeError(failure, t)}</FormAlert> : null}
      <Button
        testID="society-save"
        label={form.formState.isSubmitting ? t('society.saving') : t('society.save')}
        disabled={form.formState.isSubmitting}
        onPress={() => void submit()}
      />
      <Button testID="society-cancel" variant="outline" label={t('society.cancel')} onPress={() => onDone(false)} />
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
});
