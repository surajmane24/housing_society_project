import { StyleSheet, Text } from 'react-native';
import { colors } from '@/theme';

/**
 * The only places that show what a manager typed: plain `<Text>`, so every character appears as it was typed and a web address is no link
 * (F-008 C-4, AC-9.2). `noHtmlInNotices.test.ts` keeps it that way.
 */
export function NoticeText({ text }: { text: string }) {
  return (
    <Text style={styles.text} selectable testID="notice-text">
      {text}
    </Text>
  );
}

export function NoticeTitle({ title, large = false }: { title: string; large?: boolean }) {
  return large ? (
    <Text style={styles.large} accessibilityRole="header" testID="notice-title">
      {title}
    </Text>
  ) : (
    <Text style={styles.title}>{title}</Text>
  );
}

const styles = StyleSheet.create({
  text: { fontSize: 16, color: colors.text, lineHeight: 24 },
  title: { fontSize: 16, fontWeight: '600', color: colors.text },
  large: { fontSize: 24, fontWeight: '600', color: colors.text },
});
