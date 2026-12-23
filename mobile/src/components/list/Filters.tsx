import { useEffect, useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { TextField } from '@/components/form/TextField';
import { colors } from '@/theme';

/** Search text: the list is asked 300 ms after the last key, not on every letter (same rule as the web). */
export function SearchFilter({
  label,
  placeholder,
  value,
  onChange,
  maxLength = 100,
  testID = 'search',
}: {
  label: string;
  placeholder?: string;
  value: string;
  onChange: (text: string) => void;
  /** The longest text the server takes. */
  maxLength?: number;
  testID?: string;
}) {
  const [text, setText] = useState(value);
  useEffect(() => setText(value), [value]);
  useEffect(() => {
    if (text === value) return;
    const timer = setTimeout(() => onChange(text), 300);
    return () => clearTimeout(timer);
  }, [text, value, onChange]);
  return (
    <TextField
      testID={testID}
      label={label}
      {...(placeholder ? { placeholder } : {})}
      value={text}
      onChangeText={setText}
      maxLength={maxLength}
      autoCapitalize="none"
      autoCorrect={false}
    />
  );
}

/** One choice out of a few, as a row of chips; an empty value is "All". */
export function ChoiceFilter({
  label,
  allLabel,
  value,
  options,
  onChange,
  testID,
}: {
  label: string;
  allLabel: string;
  value: string;
  options: { value: string; label: string }[];
  onChange: (value: string) => void;
  testID: string;
}) {
  const all = [{ value: '', label: allLabel }, ...options];
  return (
    <View style={styles.field} testID={testID}>
      <Text style={styles.label}>{label}</Text>
      <View style={styles.chips}>
        {all.map((o) => (
          <Pressable
            key={o.value || 'all'}
            testID={`${testID}-${o.value || 'all'}`}
            accessibilityRole="button"
            accessibilityLabel={`${label}: ${o.label}`}
            accessibilityState={{ selected: value === o.value }}
            onPress={() => onChange(o.value)}
            style={[styles.chip, value === o.value && styles.active]}
          >
            <Text style={value === o.value ? styles.activeText : styles.chipText}>{o.label}</Text>
          </Pressable>
        ))}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  field: { gap: 6 },
  label: { fontSize: 14, fontWeight: '500', color: colors.text },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  chip: {
    paddingHorizontal: 12,
    paddingVertical: 8,
    borderRadius: 16,
    borderWidth: 1,
    borderColor: colors.inputBorder,
  },
  chipText: { color: colors.text },
  active: { backgroundColor: colors.primary, borderColor: colors.primary },
  activeText: { color: colors.onPrimary },
});
