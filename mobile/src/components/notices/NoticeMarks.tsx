import { noticeMarks } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { colors } from '@/theme';

/** Urgent, Pinned and New as words (N-7); nothing when the notice has none of them. */
export function NoticeMarks({ notice }: { notice: { urgent: boolean; pinned: boolean; isNew?: boolean } }) {
  const { t } = useTranslation();
  const marks = noticeMarks(notice);
  if (marks.length === 0) return null;
  return (
    <View style={styles.marks} testID="notice-marks">
      {marks.map((m) => (
        <Text key={m} style={[styles.mark, m === 'URGENT' && styles.urgent]}>
          {t(`notices.mark.${m}`)}
        </Text>
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  marks: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  mark: {
    color: colors.text,
    fontSize: 12,
    fontWeight: '600',
    borderWidth: 1,
    borderColor: colors.inputBorder,
    borderRadius: 8,
    paddingHorizontal: 8,
    paddingVertical: 2,
  },
  urgent: { color: colors.danger, borderColor: colors.danger },
});
