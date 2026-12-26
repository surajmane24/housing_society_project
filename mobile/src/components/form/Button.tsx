import { Pressable, StyleSheet, Text } from 'react-native';
import { colors } from '@/theme';

/** A button. `variant="outline"` for the quiet choices, `"link"` for text-only ones. */
export function Button({
  label,
  onPress,
  disabled = false,
  variant = 'primary',
  testID,
  accessibilityLabel = label,
}: {
  label: string;
  onPress: () => void;
  disabled?: boolean;
  variant?: 'primary' | 'outline' | 'link';
  testID?: string;
  /** Says more than the label where several buttons have the same one. */
  accessibilityLabel?: string;
}) {
  return (
    <Pressable
      testID={testID}
      accessibilityRole="button"
      accessibilityLabel={accessibilityLabel}
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      style={[
        styles.base,
        variant === 'primary' && styles.primary,
        variant === 'outline' && styles.outline,
        disabled && styles.disabled,
      ]}
    >
      <Text style={[styles.text, variant === 'primary' && styles.primaryText, variant === 'link' && styles.linkText]}>
        {label}
      </Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  base: { minHeight: 48, borderRadius: 8, alignItems: 'center', justifyContent: 'center', paddingHorizontal: 16 },
  primary: { backgroundColor: colors.primary },
  outline: { borderWidth: 1, borderColor: colors.inputBorder },
  disabled: { opacity: 0.5 },
  text: { fontSize: 16, fontWeight: '500', color: colors.text },
  primaryText: { color: colors.onPrimary },
  linkText: { textDecorationLine: 'underline' },
});
