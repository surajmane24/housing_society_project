import { describeError, fieldErrorTexts, useChangePersonEmail, type PersonDetails } from '@hsp/shared/api';
import { changePersonEmailSchema } from '@hsp/shared/validation';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { CheckboxGroup } from '@/components/form/CheckboxGroup';
import { EmailAddressField } from '@/components/form/EmailAddressField';
import { FormAlert } from '@/components/form/FormAlert';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** S-7 (F-025 US-9), the twin of the web form: what follows is said above the tick that the Society Admin must set (AC-9.3, 9.11). */
export function ChangeEmailForm({ person, onDone }: { person: PersonDetails; onDone: () => void }) {
  const { t } = useTranslation();
  const change = useChangePersonEmail(useHspClient(), person.id);
  const [email, setEmail] = useState('');
  const [ticks, setTicks] = useState<'yes'[]>([]);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [failure, setFailure] = useState<string | null>(null);

  const submit = async () => {
    setFailure(null);
    const parsed = changePersonEmailSchema.safeParse({ email, confirmed: ticks.length > 0 });
    if (!parsed.success) {
      setErrors(Object.fromEntries(parsed.error.issues.map((i) => [String(i.path[0]), t(i.message)])));
      return;
    }
    setErrors({});
    try {
      await change.mutateAsync({ ...parsed.data, version: person.version });
      onDone();
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      if (fields.email) setErrors({ email: fields.email });
      else setFailure(describeError(error, t));
    }
  };

  return (
    <View style={styles.card} testID="person-email-form">
      <Text style={styles.title}>{t('personEmail.title', { name: person.name })}</Text>
      <EmailAddressField
        testID="person-new-email"
        label={t('changeEmail.newAddress')}
        value={email}
        onChangeText={setEmail}
        error={errors.email}
      />
      <CheckboxGroup
        testID="person-email-confirm"
        legend={t('personEmail.text')}
        options={[{ value: 'yes', label: t('personEmail.confirm') }]}
        value={ticks}
        onChange={setTicks}
        error={errors.confirmed}
      />
      {failure ? <FormAlert>{failure}</FormAlert> : null}
      <Button
        testID="person-email-save"
        label={change.isPending ? t('personEmail.saving') : t('personEmail.save')}
        disabled={change.isPending}
        onPress={() => void submit()}
      />
      <Button testID="person-email-cancel" variant="outline" label={t('people.form.cancel')} onPress={onDone} />
    </View>
  );
}

const styles = StyleSheet.create({
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 16, gap: 12 },
  title: { fontSize: 18, fontWeight: '600', color: colors.text },
});
