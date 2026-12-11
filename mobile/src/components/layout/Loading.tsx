import { ActivityIndicator, StyleSheet, Text, View } from 'react-native';
import { useTranslation } from 'react-i18next';
import { colors } from '@/theme';

/** A neutral loading state while the session is checked: no flash of the login screen. */
export function Loading() {
  const { t } = useTranslation();
  return (
    <View style={styles.box} accessibilityRole="progressbar" accessibilityLabel={t('session.starting')}>
      <ActivityIndicator />
      <Text style={styles.text}>{t('session.starting')}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  box: { flex: 1, alignItems: 'center', justifyContent: 'center', gap: 8 },
  text: { color: colors.muted },
});
