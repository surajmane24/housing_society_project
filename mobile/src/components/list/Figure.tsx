import { useRouter, type Href } from 'expo-router';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { colors } from '@/theme';

/**
 * One number with its label above and a line below it, the twin of the web `Figure`. It takes the whole width and has no fixed size, so a long
 * amount or label wraps and is never cut or made smaller (F-012 AC-12.4). With `link` it opens the list that shows the same number. A screen
 * reader hears it as one: "Total dues, ₹4,85,120.00, 61 flats, open the dues list".
 */
export function Figure({
  label,
  value,
  spoken = value,
  sub,
  link,
  testID,
}: {
  label: string;
  value: string;
  /** The value for a screen reader when it reads differently, e.g. "minus ₹12,000.00" for "−₹12,000.00". */
  spoken?: string;
  sub?: string;
  link?: { href: string; opens: string };
  testID: string;
}) {
  const router = useRouter();
  const words = [label, spoken, sub, link?.opens].filter(Boolean).join(', ');
  const content = (
    <>
      <Text style={styles.label}>{label}</Text>
      <Text style={[styles.value, link && styles.link]}>{link ? `${value} ›` : value}</Text>
      {sub ? <Text style={styles.label}>{sub}</Text> : null}
    </>
  );
  if (!link)
    return (
      <View testID={testID} accessible accessibilityLabel={words} style={styles.figure}>
        {content}
      </View>
    );
  return (
    <Pressable
      testID={testID}
      accessibilityRole="link"
      accessibilityLabel={words}
      onPress={() => router.push(link.href as Href)}
      style={styles.figure}
    >
      {content}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  figure: { borderWidth: 1, borderColor: colors.border, borderRadius: 8, padding: 12, gap: 4 },
  label: { fontSize: 14, color: colors.muted },
  value: { fontSize: 20, fontWeight: '600', color: colors.text },
  link: { textDecorationLine: 'underline' },
});
