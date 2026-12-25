import { StyleSheet, Text, TextInput, View, type TextInputProps } from 'react-native';
import { colors } from '@/theme';

/** A labelled text input with its error, for react-hook-form's `Controller` (generic for every form of the app). */
export function TextField({
  label,
  hint,
  error,
  style,
  testID,
  ...input
}: TextInputProps & { label: string; hint?: string | undefined; error?: string | undefined; testID: string }) {
  return (
    <View style={styles.field}>
      <Text style={styles.label}>{label}</Text>
      <TextInput
        testID={testID}
        accessibilityLabel={label}
        placeholderTextColor={colors.muted}
        style={[styles.input, input.multiline && styles.multiline, error ? styles.invalid : null, style]}
        {...input}
      />
      {hint ? <Text style={styles.hint}>{hint}</Text> : null}
      {error ? (
        <Text testID={`${testID}-error`} accessibilityRole="alert" style={styles.error}>
          {error}
        </Text>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  field: { gap: 6 },
  label: { fontSize: 14, fontWeight: '500', color: colors.text },
  input: {
    minHeight: 48,
    borderWidth: 1,
    borderColor: colors.inputBorder,
    borderRadius: 8,
    paddingHorizontal: 12,
    fontSize: 16,
    color: colors.text,
  },
  multiline: { minHeight: 120, paddingVertical: 12, textAlignVertical: 'top' },
  hint: { color: colors.muted, fontSize: 14 },
  invalid: { borderColor: colors.danger },
  error: { color: colors.danger, fontSize: 14 },
});
