import { useHealth } from '@hsp/shared/api';
import { LANGUAGES } from '@hsp/shared/i18n';
import Constants from 'expo-constants';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/providers';

/** F-001 starter screen: same content as the web page, with React Native components. */
export function StarterStatus() {
  const { t, i18n } = useTranslation();
  const health = useHealth(useHspClient());
  const state = health.isPending ? 'checking' : health.isError ? 'unreachable' : 'connected';
  const badgeColor = state === 'connected' ? '#15803d' : state === 'unreachable' ? '#b91c1c' : '#6b7280';

  return (
    <View style={styles.card}>
      <Text style={styles.title}>{t('app.name')}</Text>
      <View style={styles.row}>
        <Text>{t('status.api')}: </Text>
        <Text testID="api-status" style={[styles.badge, { backgroundColor: badgeColor }]}>
          {t(`status.${state}`)}
        </Text>
      </View>
      <Text>
        {t('starter.version')}: <Text testID="app-version">{Constants.expoConfig?.version ?? '0.1.0'}</Text>
      </Text>
      <View style={styles.row}>
        <Text>{t('starter.language')}: </Text>
        {LANGUAGES.map((l) => (
          <Pressable
            key={l.code}
            accessibilityRole="button"
            accessibilityState={{ selected: i18n.resolvedLanguage === l.code }}
            onPress={() => void i18n.changeLanguage(l.code)}
            style={[styles.lang, i18n.resolvedLanguage === l.code && styles.langActive]}
          >
            <Text style={i18n.resolvedLanguage === l.code ? styles.langActiveText : undefined}>{l.nativeName}</Text>
          </Pressable>
        ))}
      </View>
      <Text testID="devanagari-line" style={styles.devanagari}>
        {t('test.devanagari')}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    margin: 24,
    padding: 24,
    gap: 16,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: '#e5e5e5',
    backgroundColor: '#fff',
  },
  title: { fontSize: 24, fontWeight: '600' },
  row: { flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap', gap: 8 },
  badge: { color: '#fff', paddingHorizontal: 8, paddingVertical: 2, borderRadius: 6, overflow: 'hidden' },
  lang: { paddingHorizontal: 10, paddingVertical: 6, borderRadius: 6, borderWidth: 1, borderColor: '#d4d4d4' },
  langActive: { backgroundColor: '#171717', borderColor: '#171717' },
  langActiveText: { color: '#fff' },
  devanagari: { fontSize: 18 },
});
