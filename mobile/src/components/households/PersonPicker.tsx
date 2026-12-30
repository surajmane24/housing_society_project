import { usePeople, type PersonListItem } from '@hsp/shared/api';
import type { PersonChoiceInput } from '@hsp/shared/validation';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { EmailAddressField } from '@/components/form/EmailAddressField';
import { TextField } from '@/components/form/TextField';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/**
 * The person of a link on the phone: somebody who is in HSP already, found by name or number, or a new person by name, mobile
 * number and e-mail address (F-025 AC-6.2; the twin of the web `PersonPicker`). A deactivated person can be chosen with "give access back".
 */
export function PersonPicker({
  testID,
  value,
  onChange,
  error,
  errors,
}: {
  testID: string;
  value: PersonChoiceInput;
  onChange: (value: PersonChoiceInput) => void;
  error?: string | undefined;
  errors?: { name?: string | undefined; mobile?: string | undefined; email?: string | undefined };
}) {
  const { t } = useTranslation();
  const client = useHspClient();
  const [mode, setMode] = useState<'existing' | 'new'>(value.name || value.mobile || value.email ? 'new' : 'existing');
  const [text, setText] = useState('');
  const [search, setSearch] = useState('');
  const [chosen, setChosen] = useState<PersonListItem | null>(null);
  useEffect(() => {
    const timer = setTimeout(() => setSearch(text.trim()), 300);
    return () => clearTimeout(timer);
  }, [text]);
  const results = usePeople(client, { search, size: 5 }, mode === 'existing' && !chosen && search.length >= 2);
  const switchTo = (next: 'existing' | 'new') => {
    setMode(next);
    setChosen(null);
    onChange({});
  };
  return (
    <View style={styles.box} testID={testID}>
      <Text style={styles.legend}>{t('households.picker.label')}</Text>
      <View style={styles.row}>
        <Button
          testID={`${testID}-existing`}
          variant={mode === 'existing' ? 'primary' : 'outline'}
          label={t('households.picker.useExisting')}
          onPress={() => switchTo('existing')}
        />
        <Button
          testID={`${testID}-new`}
          variant={mode === 'new' ? 'primary' : 'outline'}
          label={t('households.picker.useNew')}
          onPress={() => switchTo('new')}
        />
      </View>
      {mode === 'existing' && chosen ? (
        <View style={styles.box}>
          <Text testID={`${testID}-chosen`}>{t('households.picker.chosen', { name: chosen.name })}</Text>
          <Text style={styles.muted}>{chosen.maskedMobile}</Text>
          {chosen.status === 'DEACTIVATED' ? (
            <Button
              testID={`${testID}-reactivate`}
              variant={value.reactivate ? 'primary' : 'outline'}
              label={t('households.picker.reactivate')}
              onPress={() => onChange({ memberId: chosen.id, reactivate: !value.reactivate })}
            />
          ) : null}
          <Button
            testID={`${testID}-change`}
            variant="outline"
            label={t('households.picker.change')}
            onPress={() => switchTo('existing')}
          />
        </View>
      ) : null}
      {mode === 'existing' && !chosen ? (
        <View style={styles.box}>
          <TextField
            testID={`${testID}-search`}
            label={t('households.picker.search')}
            value={text}
            onChangeText={setText}
            autoCapitalize="none"
          />
          {search.length >= 2 && results.data && results.data.items.length === 0 ? (
            <Text style={styles.muted}>{t('households.picker.noResult')}</Text>
          ) : null}
          {(results.data?.items ?? []).map((p) => (
            <Pressable
              key={p.id}
              testID={`${testID}-result-${p.id}`}
              accessibilityRole="button"
              accessibilityLabel={`${p.name} ${p.maskedMobile}`}
              style={styles.result}
              onPress={() => {
                setChosen(p);
                onChange({ memberId: p.id });
              }}
            >
              <Text style={styles.name}>{p.name}</Text>
              <Text style={styles.muted}>{p.maskedMobile}</Text>
            </Pressable>
          ))}
        </View>
      ) : null}
      {mode === 'new' ? (
        <View style={styles.box}>
          <TextField
            testID={`${testID}-name`}
            label={t('households.picker.name')}
            value={value.name ?? ''}
            onChangeText={(v) => onChange({ ...value, name: v })}
            error={errors?.name}
          />
          <TextField
            testID={`${testID}-mobile`}
            label={t('households.picker.mobile')}
            keyboardType="phone-pad"
            value={value.mobile ?? ''}
            onChangeText={(v) => onChange({ ...value, mobile: v })}
            error={errors?.mobile}
          />
          <EmailAddressField
            testID={`${testID}-email`}
            value={value.email ?? ''}
            onChangeText={(v) => onChange({ ...value, email: v })}
            error={errors?.email}
          />
        </View>
      ) : null}
      {error ? (
        <Text testID={`${testID}-error`} accessibilityRole="alert" style={styles.error}>
          {error}
        </Text>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { gap: 8 },
  row: { gap: 8 },
  legend: { fontSize: 14, fontWeight: '500', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  name: { fontSize: 16, fontWeight: '500', color: colors.text },
  result: { borderWidth: 1, borderColor: colors.border, borderRadius: 8, padding: 12, gap: 2 },
  error: { color: colors.danger, fontSize: 14 },
});
