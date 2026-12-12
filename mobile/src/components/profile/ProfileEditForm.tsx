import { describeError, fieldErrorTexts, useUpdateMe, type Me } from '@hsp/shared/api';
import { profileEditSchema } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { LanguageChoice } from '@/components/form/LanguageChoice';
import { TextField } from '@/components/form/TextField';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

type Values = { name: string; email: string; language: 'en' | 'hi' | 'mr' };

/** S-8, edit part: name, email and language (AC-7.2, 7.4, 7.5). The number, roles and flat are not here on purpose. */
export function ProfileEditForm({ me, onDone }: { me: Me; onDone: () => void }) {
  const { t } = useTranslation();
  const update = useUpdateMe(useHspClient());
  const [failure, setFailure] = useState<string | null>(null);
  const form = useForm<Values>({
    resolver: zodResolver(profileEditSchema),
    defaultValues: { name: me.name, email: me.email ?? '', language: me.language as Values['language'] },
  });
  const errors = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);
  const submit = form.handleSubmit(async (values) => {
    setFailure(null);
    try {
      await update.mutateAsync({ ...values, version: me.version });
      onDone();
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      for (const field of ['name', 'email', 'language'] as const) {
        if (fields[field]) form.setError(field, { message: fields[field] });
      }
      if (Object.keys(fields).length === 0) setFailure(describeError(error, t));
    }
  });
  return (
    <View style={styles.card} testID="profile-edit-form">
      <Text style={styles.title}>{t('profile.editTitle')}</Text>
      <Controller
        control={form.control}
        name="name"
        render={({ field }) => (
          <TextField
            testID="profile-edit-name"
            label={t('profile.name')}
            value={field.value}
            onChangeText={field.onChange}
            error={msg(errors.name?.message)}
          />
        )}
      />
      <Controller
        control={form.control}
        name="email"
        render={({ field }) => (
          <TextField
            testID="profile-edit-email"
            label={t('profile.email')}
            keyboardType="email-address"
            autoCapitalize="none"
            value={field.value}
            onChangeText={field.onChange}
            error={msg(errors.email?.message)}
          />
        )}
      />
      <Text style={styles.muted}>{t('profile.emailHint')}</Text>
      <Text style={styles.label}>{t('profile.language')}</Text>
      <LanguageChoice
        value={form.watch('language')}
        onChange={(code) => form.setValue('language', code as Values['language'])}
      />
      <Text style={styles.muted}>{t('profile.numberHint')}</Text>
      {failure ? <FormAlert>{failure}</FormAlert> : null}
      <Button
        testID="profile-edit-save"
        label={form.formState.isSubmitting ? t('profile.saving') : t('profile.save')}
        disabled={form.formState.isSubmitting}
        onPress={() => void submit()}
      />
      <Button testID="profile-edit-cancel" variant="outline" label={t('profile.cancel')} onPress={onDone} />
    </View>
  );
}

const styles = StyleSheet.create({
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 16, gap: 12 },
  title: { fontSize: 18, fontWeight: '600', color: colors.text },
  label: { fontSize: 14, fontWeight: '500', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
});
