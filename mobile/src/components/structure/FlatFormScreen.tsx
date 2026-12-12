import {
  ApiError,
  FLAT_TYPES,
  FLAT_USES,
  defaultUseFor,
  describeError,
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
import { useRouter } from 'expo-router';
import { useEffect, useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Switch, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { ChoiceField } from '@/components/form/ChoiceField';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { AppScreen } from '@/components/layout/AppScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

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
type Field = keyof FlatFormInput;
const FIELDS: Field[] = ['wingId', 'number', 'floor', 'type', 'use', 'area', 'shareCertificateNo', 'ownerLivesHere'];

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

  if (id && flat.isPending) {
    return (
      <AppScreen>
        <Text style={styles.muted}>{t('common.loading')}</Text>
      </AppScreen>
    );
  }
  if (id && !loaded) {
    return (
      <AppScreen>
        <FormAlert>
          {flat.error instanceof ApiError && flat.error.status === 404
            ? t('flats.notFound')
            : describeError(flat.error, t)}
        </FormAlert>
      </AppScreen>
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
      router.replace(`/flats/${saved.id}`);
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
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header">
        {loaded ? t('flats.form.editTitle', { label: loaded.label }) : t('flats.form.addTitle')}
      </Text>
      <Controller
        control={form.control}
        name="wingId"
        render={({ field }) => (
          <ChoiceField
            testID="flat-wing"
            label={t('flats.form.wing')}
            options={(wings.data?.items ?? []).map((w) => ({ value: w.id, label: w.code }))}
            value={field.value}
            onChange={field.onChange}
            error={msg(errors.wingId?.message)}
            changeLabel={t('common.change')}
            chooseLabel={t('flats.form.chooseWing')}
          />
        )}
      />
      <Controller
        control={form.control}
        name="number"
        render={({ field }) => (
          <TextField
            testID="flat-number"
            label={t('flats.form.number')}
            autoCapitalize="characters"
            value={field.value}
            onChangeText={field.onChange}
            error={msg(errors.number?.message)}
          />
        )}
      />
      <Text style={styles.muted}>{t('flats.form.numberHint')}</Text>
      <Controller
        control={form.control}
        name="floor"
        render={({ field }) => (
          <TextField
            testID="flat-floor"
            label={t('flats.form.floor')}
            keyboardType="numbers-and-punctuation"
            value={field.value}
            onChangeText={field.onChange}
            error={msg(errors.floor?.message)}
          />
        )}
      />
      <Text style={styles.muted}>{t('flats.form.floorHint')}</Text>
      <Controller
        control={form.control}
        name="type"
        render={({ field }) => (
          <ChoiceField
            testID="flat-type"
            label={t('flats.form.type')}
            options={FLAT_TYPES.map((x) => ({ value: x, label: t(`structure.flatType.${x}`) }))}
            value={field.value}
            onChange={(v) => {
              field.onChange(v);
              form.setValue('use', defaultUseFor(v as FlatType));
            }}
            error={msg(errors.type?.message)}
            changeLabel={t('common.change')}
            chooseLabel={t('flats.form.type')}
          />
        )}
      />
      <Controller
        control={form.control}
        name="use"
        render={({ field }) => (
          <ChoiceField
            testID="flat-use"
            label={t('flats.form.use')}
            options={FLAT_USES.map((x) => ({ value: x, label: t(`structure.flatUse.${x}`) }))}
            value={field.value}
            onChange={field.onChange}
            error={msg(errors.use?.message)}
            changeLabel={t('common.change')}
            chooseLabel={t('flats.form.use')}
          />
        )}
      />
      <Controller
        control={form.control}
        name="area"
        render={({ field }) => (
          <TextField
            testID="flat-area"
            label={t('flats.form.area')}
            keyboardType="decimal-pad"
            value={field.value}
            onChangeText={field.onChange}
            error={msg(errors.area?.message)}
          />
        )}
      />
      {basis ? <Text style={styles.muted}>{t('flats.form.areaHint', { basis })}</Text> : null}
      <Controller
        control={form.control}
        name="shareCertificateNo"
        render={({ field }) => (
          <TextField
            testID="flat-share"
            label={t('flats.form.shareCertificateNo')}
            value={field.value}
            onChangeText={field.onChange}
            error={msg(errors.shareCertificateNo?.message)}
          />
        )}
      />
      <Controller
        control={form.control}
        name="ownerLivesHere"
        render={({ field }) => (
          <View style={styles.switchRow}>
            <Text style={styles.label}>{t('flats.form.ownerLivesHere')}</Text>
            <Switch
              testID="flat-owner-lives-here"
              accessibilityLabel={t('flats.form.ownerLivesHere')}
              value={field.value}
              onValueChange={field.onChange}
            />
          </View>
        )}
      />
      {failure !== null ? (
        <FormAlert>
          {failure instanceof ApiError && failure.code === 'CONCURRENT_MODIFICATION'
            ? t('flats.conflict')
            : describeError(failure, t)}
        </FormAlert>
      ) : null}
      <Button
        testID="flat-save"
        label={form.formState.isSubmitting ? t('flats.form.saving') : t('flats.form.save')}
        disabled={form.formState.isSubmitting}
        onPress={() => void submit()}
      />
      <Button
        testID="flat-cancel"
        variant="outline"
        label={t('flats.form.cancel')}
        onPress={() => (id ? router.replace(`/flats/${id}`) : router.replace('/flats'))}
      />
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  label: { fontSize: 16, color: colors.text, flexShrink: 1 },
  switchRow: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 12 },
});
