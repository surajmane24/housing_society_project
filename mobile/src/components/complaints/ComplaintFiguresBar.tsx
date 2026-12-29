import { useComplaintFigures, describeFailedRead } from '@hsp/shared/api';
import { COMPLAINT_FIGURE_FILTERS } from '@hsp/shared/constants';
import { ratingAverageText } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

type Figure = keyof typeof COMPLAINT_FIGURE_FILTERS;
export type FigureFilter = Partial<Record<'status' | 'pastTarget' | 'assigned', string>>;

/** The numbers of the society above the list. A press on one sets its filter and takes every other filter away (AC-6.4). */
export function ComplaintFiguresBar({
  isChosen,
  onChoose,
}: {
  isChosen: (filter: FigureFilter) => boolean;
  onChoose: (filter: FigureFilter) => void;
}) {
  const { t } = useTranslation();
  const figures = useComplaintFigures(useHspClient());
  // the list below works without the numbers
  if (figures.isError && !figures.data)
    return <Text style={styles.muted}>{describeFailedRead(figures.error, t, t('complaints.figures.loadFailed'))}</Text>;
  return (
    <View style={styles.all} accessibilityLabel={t('complaints.figures.title')}>
      <View style={styles.numbers}>
        {(Object.keys(COMPLAINT_FIGURE_FILTERS) as Figure[]).map((name) => {
          const selected = isChosen(COMPLAINT_FIGURE_FILTERS[name]);
          return (
            <Pressable
              key={name}
              testID={`choose-${name}`}
              accessibilityRole="button"
              accessibilityState={{ selected }}
              onPress={() => onChoose(COMPLAINT_FIGURE_FILTERS[name])}
              style={[styles.figure, selected && styles.selected]}
            >
              <Text style={styles.number} testID={`figure-${name}`}>
                {figures.data?.[name] ?? '…'}
              </Text>
              <Text style={[styles.text, selected && styles.underlined]}>{t(`complaints.figures.${name}`)}</Text>
            </Pressable>
          );
        })}
      </View>
      {figures.data ? (
        <Text style={styles.text} testID="figure-rating">
          {ratingAverageText(figures.data, t)}
        </Text>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  all: { gap: 8 },
  numbers: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
  figure: {
    flexGrow: 1,
    flexBasis: '45%',
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: 8,
    padding: 12,
    gap: 4,
  },
  selected: { borderWidth: 2, borderColor: colors.primary, backgroundColor: colors.soft },
  number: { fontSize: 24, fontWeight: '600', color: colors.text },
  text: { fontSize: 14, color: colors.text },
  underlined: { textDecorationLine: 'underline' },
  muted: { fontSize: 14, color: colors.muted },
});
