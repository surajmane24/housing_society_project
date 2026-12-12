import { Pressable, StyleSheet, Text, View } from 'react-native';
import { colors } from '@/theme';

/** A group of check boxes (several choices from a list), with its error. Generic: roles today, any list tomorrow. */
export function CheckboxGroup<V extends string>({
  legend,
  options,
  value,
  onChange,
  disabled = false,
  hint,
  error,
  testID,
}: {
  legend: string;
  options: { value: V; label: string }[];
  value: V[];
  onChange: (value: V[]) => void;
  disabled?: boolean;
  hint?: string | undefined;
  error?: string | undefined;
  testID: string;
}) {
  const toggle = (v: V) => onChange(value.includes(v) ? value.filter((x) => x !== v) : [...value, v]);
  return (
    <View style={styles.group} testID={testID}>
      <Text style={styles.legend}>{legend}</Text>
      {options.map((o) => {
        const checked = value.includes(o.value);
        return (
          <Pressable
            key={o.value}
            testID={`${testID}-${o.value}`}
            accessibilityRole="checkbox"
            accessibilityLabel={o.label}
            accessibilityState={{ checked, disabled }}
            disabled={disabled}
            onPress={() => toggle(o.value)}
            style={[styles.option, disabled && styles.disabled]}
          >
            <View style={[styles.box, checked && styles.boxChecked]}>
              {checked ? <Text style={styles.tick}>✓</Text> : null}
            </View>
            <Text style={styles.label}>{o.label}</Text>
          </Pressable>
        );
      })}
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
  group: { gap: 4 },
  legend: { fontSize: 14, fontWeight: '500', color: colors.text },
  option: { flexDirection: 'row', alignItems: 'center', gap: 12, minHeight: 44 },
  disabled: { opacity: 0.5 },
  box: {
    width: 24,
    height: 24,
    borderRadius: 4,
    borderWidth: 1,
    borderColor: colors.inputBorder,
    alignItems: 'center',
    justifyContent: 'center',
  },
  boxChecked: { backgroundColor: colors.primary, borderColor: colors.primary },
  tick: { color: colors.onPrimary, fontSize: 16 },
  label: { fontSize: 16, color: colors.text },
  hint: { color: colors.muted, fontSize: 14 },
  error: { color: colors.danger, fontSize: 14 },
});
