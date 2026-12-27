import { zodResolver } from '@hookform/resolvers/zod';
import { describeError, fieldErrorTexts, useActivate, useMe, type Me } from '@hsp/shared/api';
import { profileSchema } from '@hsp/shared/validation';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { LanguageChoice } from '@/components/form/LanguageChoice';
import { TextField } from '@/components/form/TextField';
import { AppScreen } from '@/components/layout/AppScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** S-3: the first login. The person checks the name, chooses the language and reads the privacy note (AC-5.6, Q11). */
export function WelcomeScreen() {
  const me = useMe(useHspClient()).data;
  return me ? <WelcomeForm me={me} /> : null;
}

function WelcomeForm({ me }: { me: Me }) {
  const { t } = useTranslation();
  const activate = useActivate(useHspClient());
  const [failure, setFailure] = useState<string | null>(null);
  const form = useForm({
    resolver: zodResolver(profileSchema),
    defaultValues: { name: me.name, language: me.language as 'en' | 'hi' | 'mr' },
  });
  const nameError = form.formState.errors.name?.message;

  const submit = form.handleSubmit(async (values) => {
    setFailure(null);
    try {
      await activate.mutateAsync({ ...values, version: me.version });
      // the navigation guard moves on to the home screen once the status is "active"
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      if (fields.name) form.setError('name', { message: fields.name });
      else setFailure(describeError(error, t));
    }
  });

  return (
    <AppScreen center>
      <Text style={styles.title}>{t('welcome.title')}</Text>
      <Text>{t('welcome.intro')}</Text>
      <Controller
        control={form.control}
        name="name"
        render={({ field }) => (
          <TextField
            testID="name-input"
            label={t('welcome.name')}
            value={field.value}
            onChangeText={field.onChange}
            onBlur={field.onBlur}
            autoComplete="name"
            textContentType="name"
            error={nameError ? t(nameError) : undefined}
          />
        )}
      />
      <View style={styles.group}>
        <Text style={styles.label}>{t('welcome.language')}</Text>
        <LanguageChoice
          value={form.watch('language')}
          onChange={(code) => form.setValue('language', code as 'en' | 'hi' | 'mr')}
        />
      </View>
      {me.email ? (
        <View style={styles.note} testID="welcome-email">
          <Text style={styles.label}>{t('loginEmail.yours')}</Text>
          <Text>{me.email}</Text>
          <Text>{t('loginEmail.mailboxSelf')}</Text>
        </View>
      ) : null}
      <View style={styles.note} testID="privacy-note">
        <Text style={styles.label}>{t('welcome.privacyTitle')}</Text>
        <Text>{t('welcome.privacy')}</Text>
      </View>
      {failure && <FormAlert>{failure}</FormAlert>}
      <Button
        testID="continue"
        label={form.formState.isSubmitting ? t('welcome.saving') : t('welcome.continue')}
        disabled={form.formState.isSubmitting}
        onPress={() => void submit()}
      />
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  label: { fontSize: 14, fontWeight: '500', color: colors.text },
  group: { gap: 8 },
  note: { backgroundColor: colors.soft, borderRadius: 8, padding: 12, gap: 4 },
});
