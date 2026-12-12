import { StyleSheet, Text, View } from 'react-native';
import { colors } from '@/theme';

/** A message for the whole form or screen. */
export function FormAlert({ children, tone = 'error' }: { children: string; tone?: 'error' | 'info' }) {
  return (
    <View
      accessibilityRole="alert"
      accessibilityLiveRegion="polite"
      style={[styles.box, tone === 'error' ? styles.error : styles.info]}
    >
      <Text style={tone === 'error' ? styles.errorText : styles.infoText}>{children}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  box: { borderWidth: 1, borderRadius: 8, padding: 12 },
  error: { borderColor: colors.danger },
  info: { borderColor: colors.border, backgroundColor: colors.soft },
  errorText: { color: colors.danger },
  infoText: { color: colors.text },
});
