import {
  ApiError,
  COMMITTEE_ROLES,
  describeError,
  fieldErrorTexts,
  useInvite,
  useMe,
  type PersonDetails,
} from '@hsp/shared/api';
import { buildInviteText } from '@hsp/shared/auth';
import { inviteSchema, normalizeMobile } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { Share, StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { CheckboxGroup } from '@/components/form/CheckboxGroup';
import { EmailAddressField } from '@/components/form/EmailAddressField';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { AppScreen } from '@/components/layout/AppScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

type FormValues = { name: string; mobile: string; email: string; roles: (typeof COMMITTEE_ROLES)[number][] };
const EMPTY: FormValues = { name: '', mobile: '', email: '', roles: [] };

/** S-6: invite a person (AC-5.1 to 5.5). The system sends nothing: the admin shares the text (Q6), here with the phone's share sheet. */
export function InviteScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const me = useMe(client).data;
  const invite = useInvite(client);
  const [failure, setFailure] = useState<{ text: string; existingId?: string } | null>(null);
  const [created, setCreated] = useState<PersonDetails | null>(null);
  const [shared, setShared] = useState(false);
  const form = useForm<FormValues>({ resolver: zodResolver(inviteSchema), defaultValues: EMPTY });
  const errors = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);

  const submit = form.handleSubmit(async (values) => {
    setFailure(null);
    try {
      setCreated(
        await invite.mutateAsync({
          name: values.name,
          mobile: normalizeMobile(values.mobile) ?? values.mobile,
          email: values.email,
          roles: values.roles,
        }),
      );
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      for (const field of ['name', 'mobile', 'email', 'roles'] as const) {
        if (fields[field]) form.setError(field, { message: fields[field] });
      }
      if (Object.keys(fields).length === 0) {
        const existing =
          error instanceof ApiError && error.code === 'MOBILE_IN_USE'
            ? String(error.details.existingPersonId ?? '')
            : '';
        setFailure({ text: describeError(error, t), ...(existing ? { existingId: existing } : {}) });
      }
    }
  });

  if (!me) return null;
  if (created) {
    const text = buildInviteText(t, { societyName: me.society.name, webAppUrl: me.webAppUrl });
    return (
      <AppScreen>
        <Text style={styles.title} testID="invite-saved">
          {t('people.invited.title')}
        </Text>
        <Text>{t('people.invited.text', { name: created.name })}</Text>
        <Text style={styles.muted}>{t('people.invited.preview')}</Text>
        <Text style={styles.preview} testID="invite-text">
          {text}
        </Text>
        {shared ? <FormAlert tone="info">{t('people.invited.copied')}</FormAlert> : null}
        <Button
          testID="invite-share"
          label={t('people.invited.copy')}
          onPress={() => {
            void Share.share({ message: text }).then((r) => setShared(r.action === Share.sharedAction));
          }}
        />
        <Button
          testID="invite-another"
          variant="outline"
          label={t('people.invited.another')}
          onPress={() => {
            setCreated(null);
            setShared(false);
            form.reset(EMPTY);
          }}
        />
        <Button
          testID="invite-to-list"
          variant="outline"
          label={t('people.invited.toList')}
          onPress={() => router.replace('/people')}
        />
      </AppScreen>
    );
  }

  return (
    <AppScreen>
      <Text style={styles.title}>{t('people.form.inviteTitle')}</Text>
      <Controller
        control={form.control}
        name="name"
        render={({ field }) => (
          <TextField
            testID="invite-name"
            label={t('people.form.name')}
            value={field.value}
            onChangeText={field.onChange}
            error={msg(errors.name?.message)}
          />
        )}
      />
      <Controller
        control={form.control}
        name="mobile"
        render={({ field }) => (
          <TextField
            testID="invite-mobile"
            label={t('people.form.mobile')}
            keyboardType="phone-pad"
            value={field.value}
            onChangeText={field.onChange}
            error={msg(errors.mobile?.message)}
          />
        )}
      />
      <Text style={styles.muted}>{t('people.form.mobileHint')}</Text>
      <Controller
        control={form.control}
        name="email"
        render={({ field }) => (
          <EmailAddressField
            testID="invite-email"
            value={field.value}
            onChangeText={field.onChange}
            error={msg(errors.email?.message)}
          />
        )}
      />
      <Controller
        control={form.control}
        name="roles"
        render={({ field }) => (
          <CheckboxGroup
            testID="invite-roles"
            legend={t('people.form.roles')}
            options={COMMITTEE_ROLES.map((r) => ({ value: r, label: t(`roles.${r}`) }))}
            value={field.value}
            onChange={(v) => {
              field.onChange(v);
              if (form.formState.isSubmitted) void form.trigger('roles');
            }}
            error={msg(errors.roles?.message)}
          />
        )}
      />
      <Text style={styles.muted} testID="residents-on-flat">
        {t('people.residentsOnFlat')}
      </Text>
      <Button
        testID="invite-to-flats"
        variant="link"
        label={t('people.goToFlats')}
        onPress={() => router.push('/flats')}
      />
      {failure ? (
        <View style={styles.failure}>
          <FormAlert>{failure.text}</FormAlert>
          {failure.existingId ? (
            <Button
              testID="invite-open-existing"
              variant="link"
              label={t('people.details.title')}
              onPress={() => router.push(`/people/${failure.existingId}`)}
            />
          ) : null}
        </View>
      ) : null}
      <Button
        testID="invite-submit"
        label={form.formState.isSubmitting ? t('people.form.inviting') : t('people.form.invite')}
        disabled={form.formState.isSubmitting}
        onPress={() => void submit()}
      />
      <Button testID="invite-cancel" variant="outline" label={t('people.form.cancel')} onPress={() => router.back()} />
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  preview: { backgroundColor: colors.soft, borderRadius: 8, padding: 12, fontSize: 14, color: colors.text },
  failure: { gap: 4 },
});
