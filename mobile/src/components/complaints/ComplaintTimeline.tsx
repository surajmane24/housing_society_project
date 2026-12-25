import { formatDateTime, removedText } from '@hsp/shared/format';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { PlainLine, PlainText } from '@/components/text/PlainText';
import { colors } from '@/theme';
import { Heading } from './ComplaintParts';

/** One line of the history. The screen of each view makes it from its own type of entry. */
export interface TimelineLine {
  id: string;
  at: string;
  /** "You", "Committee", "HSP", or for a handler the name. */
  by: string;
  /** What happened, as words. */
  what: string;
  /** Only handlers read it; it looks different and says so. */
  internal?: boolean;
  /** Facts of HSP about it, never a text of a person. */
  facts?: string[];
  /** What a person wrote. */
  text?: string | null | undefined;
  /** The text was taken away then. */
  textRemovedAt?: string | null | undefined;
  photos?: ReactNode;
}

/** The history with the comments, oldest first (AC-4.3, AC-6.5): the same look for both views. */
export function ComplaintTimeline({ lines }: { lines: TimelineLine[] }) {
  const { t } = useTranslation();
  return (
    <View style={styles.all} testID="complaint-history">
      <Heading text={t('complaints.history.title')} />
      {lines.map((line) => (
        <View
          key={line.id}
          testID={line.internal ? 'history-note' : 'history-line'}
          style={[styles.line, line.internal && styles.internal]}
        >
          <PlainLine text={line.by} />
          <Text style={styles.what}>{line.what}</Text>
          <Text style={styles.muted}>{formatDateTime(line.at)}</Text>
          {line.facts?.map((fact) => (
            <Text key={fact} style={styles.fact}>
              {fact}
            </Text>
          ))}
          {line.textRemovedAt ? (
            <Text style={styles.gone}>{removedText(line.textRemovedAt, t)}</Text>
          ) : line.text ? (
            <PlainText text={line.text} />
          ) : null}
          {line.photos}
        </View>
      ))}
    </View>
  );
}

/** What only the committee reads looks the same in the history and in the box where it is written. */
export const INTERNAL_LOOK = { borderColor: '#b45309', borderStyle: 'dashed', backgroundColor: colors.soft } as const;

const styles = StyleSheet.create({
  all: { gap: 16 },
  line: { gap: 4, borderLeftWidth: 4, borderColor: colors.border, paddingLeft: 12, paddingVertical: 4 },
  internal: { ...INTERNAL_LOOK, borderWidth: 2, borderRadius: 8, padding: 12 },
  what: { color: colors.text, fontSize: 14, fontWeight: '500' },
  fact: { color: colors.text, fontSize: 14 },
  muted: { color: colors.muted, fontSize: 14 },
  gone: { color: colors.muted, fontSize: 14, fontStyle: 'italic' },
});
