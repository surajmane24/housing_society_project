import { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { colors } from '@/theme';

/**
 * One choice out of a list in a form, with its error: the phone twin of a web select. A short list is a row of chips; a
 * long one (the 36 states) shows the chosen entry and opens the list with "Change".
 */
export function ChoiceField({
  label,
  options,
  value,
  onChange,
  error,
  testID,
  changeLabel,
  chooseLabel,
  collapseAfter = 12,
}: {
  label: string;
  options: { value: string; label: string }[];
  value: string;
  onChange: (value: string) => void;
  error?: string | undefined;
  testID: string;
  changeLabel: string;
  chooseLabel: string;
  collapseAfter?: number;
}) {
  const long = options.length > collapseAfter;
  const [open, setOpen] = useState(!long || value === '');
  const chosen = options.find((o) => o.value === value);
  return (
    <View style={styles.field} testID={testID}>
      <Text style={styles.label}>{label}</Text>
      {long && !open ? (
        <View style={styles.chosen}>
          <Text style={styles.chosenText} testID={`${testID}-chosen`}>
            {chosen?.label ?? chooseLabel}
          </Text>
          <Pressable
            testID={`${testID}-change`}
            accessibilityRole="button"
            accessibilityLabel={`${label}: ${changeLabel}`}
            onPress={() => setOpen(true)}
          >
            <Text style={styles.link}>{changeLabel}</Text>
          </Pressable>
        </View>
      ) : (
        <View style={styles.chips}>
          {options.map((o) => (
            <Pressable
              key={o.value}
              testID={`${testID}-${o.value}`}
              accessibilityRole="button"
              accessibilityLabel={`${label}: ${o.label}`}
              accessibilityState={{ selected: value === o.value }}
              onPress={() => {
                onChange(o.value);
                if (long) setOpen(false);
              }}
              style={[styles.chip, value === o.value && styles.active]}
            >
              <Text style={value === o.value ? styles.activeText : styles.chipText}>{o.label}</Text>
            </Pressable>
          ))}
        </View>
      )}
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
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  chip: { paddingHorizontal: 12, paddingVertical: 8, borderRadius: 16, borderWidth: 1, borderColor: colors.border },
  active: { backgroundColor: colors.primary, borderColor: colors.primary },
  chipText: { color: colors.text, fontSize: 14 },
  activeText: { color: colors.onPrimary, fontSize: 14 },
  chosen: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 12, minHeight: 48 },
  chosenText: { fontSize: 16, color: colors.text, flexShrink: 1 },
  link: { color: colors.primary, fontSize: 14, textDecorationLine: 'underline' },
  error: { color: colors.danger, fontSize: 14 },
});
