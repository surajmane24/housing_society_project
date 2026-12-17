import type { ReactNode } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { colors } from '@/theme';

/** The details of one thing as labelled values, one under the other: person, society, flat (the twin of the web `DetailsList`). */
export function DetailsList({ rows }: { rows: { key: string; label: string; value: ReactNode }[] }) {
  return (
    <View style={styles.list}>
      {rows.map((r) => (
        <View key={r.key} style={styles.row} testID={`detail-${r.key}`}>
          <Text style={styles.label}>{r.label}</Text>
          <Text style={styles.value}>{r.value}</Text>
        </View>
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  list: { gap: 12, borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12 },
  row: { gap: 2 },
  label: { color: colors.muted, fontSize: 14 },
  value: { color: colors.text, fontSize: 16, fontWeight: '500', flexShrink: 1 },
});
