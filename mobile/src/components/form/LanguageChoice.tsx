import { LANGUAGES } from '@hsp/shared/i18n';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { colors } from '@/theme';

/** The language choice (English, Hindi, Marathi) from the one shared list. */
export function LanguageChoice({ value, onChange }: { value: string; onChange: (code: string) => void }) {
  return (
    <View style={styles.row}>
      {LANGUAGES.map((l) => (
        <Pressable
          key={l.code}
          accessibilityRole="button"
          accessibilityLabel={l.nativeName}
          accessibilityState={{ selected: value === l.code }}
          onPress={() => onChange(l.code)}
          style={[styles.chip, value === l.code && styles.active]}
        >
          <Text style={value === l.code ? styles.activeText : undefined}>{l.nativeName}</Text>
        </Pressable>
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  chip: {
    paddingHorizontal: 12,
    paddingVertical: 10,
    borderRadius: 8,
    borderWidth: 1,
    borderColor: colors.inputBorder,
  },
  active: { backgroundColor: colors.primary, borderColor: colors.primary },
  activeText: { color: colors.onPrimary },
});
