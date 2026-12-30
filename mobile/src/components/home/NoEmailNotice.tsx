import type { Me } from '@hsp/shared/api';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { StyleSheet, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';

/** F-025 AC-7.2: somebody who is logged in and has no address cannot log in again. It has no way to close it. */
export function NoEmailNotice({ me }: { me: Me }) {
  const { t } = useTranslation();
  const router = useRouter();
  if (me.email) return null;
  return (
    <View style={styles.box} testID="no-email-notice">
      <FormAlert>{t('home.noEmail')}</FormAlert>
      <Button testID="no-email-add" label={t('home.addEmail')} onPress={() => router.push('/profile/email')} />
    </View>
  );
}

const styles = StyleSheet.create({ box: { gap: 8 } });
