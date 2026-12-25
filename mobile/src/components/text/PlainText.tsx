import { StyleSheet, Text } from 'react-native';
import { colors } from '@/theme';

/**
 * The only places that show what a person typed: plain `<Text>`, so every character appears as it was typed and a web address is no link
 * (F-008 C-4, F-009 AC-2.5). `noHtmlInNotices.test.ts` and `noHtmlInComplaints.test.ts` keep it that way.
 */
export function PlainText({ text, testID }: { text: string; testID?: string }) {
  return (
    <Text style={styles.text} selectable testID={testID}>
      {text}
    </Text>
  );
}

/** A text of one line: a title in a list, or `large` as the heading of a screen. */
export function PlainLine({ text, large = false, testID }: { text: string; large?: boolean; testID?: string }) {
  return large ? (
    <Text style={styles.large} accessibilityRole="header" testID={testID}>
      {text}
    </Text>
  ) : (
    <Text style={styles.line} testID={testID}>
      {text}
    </Text>
  );
}

const styles = StyleSheet.create({
  text: { fontSize: 16, color: colors.text, lineHeight: 24 },
  line: { fontSize: 16, fontWeight: '600', color: colors.text },
  large: { fontSize: 24, fontWeight: '600', color: colors.text },
});
