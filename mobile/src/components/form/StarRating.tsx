import { useTranslation } from 'react-i18next';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { colors } from '@/theme';
import { Button } from './Button';

const STARS = [1, 2, 3, 4, 5];

/** 1 to 5 stars to choose (F-009 US-12); the choice is also written as words (the phone twin of the web `StarRating`). */
export function StarRating({
  label,
  value,
  onChange,
  error,
}: {
  label: string;
  /** 0: nothing chosen. */
  value: number;
  onChange: (stars: number) => void;
  error?: string | undefined;
}) {
  const { t } = useTranslation();
  return (
    <View style={styles.field} testID="star-rating">
      <Text style={styles.label}>{label}</Text>
      <View style={styles.stars}>
        {STARS.map((stars) => (
          <Pressable
            key={stars}
            testID={`star-${stars}`}
            accessibilityRole="radio"
            accessibilityLabel={stars === 1 ? t('complaints.rating.star') : t('complaints.rating.starCount', { stars })}
            accessibilityState={{ checked: value === stars }}
            onPress={() => onChange(stars)}
            style={styles.star}
          >
            <Text style={styles.sign}>{stars <= value ? '★' : '☆'}</Text>
          </Pressable>
        ))}
      </View>
      <Text style={styles.muted} testID="stars-chosen">
        {value > 0 ? t('complaints.rating.of', { stars: value }) : t('complaints.rating.clear')}
      </Text>
      {value > 0 ? (
        <Button
          testID="stars-clear"
          variant="outline"
          label={t('complaints.rating.clear')}
          onPress={() => onChange(0)}
        />
      ) : null}
      {error ? (
        <Text testID="star-rating-error" accessibilityRole="alert" style={styles.error}>
          {error}
        </Text>
      ) : null}
    </View>
  );
}

/** A rating that was given: the stars for the eye, the words for everybody. */
export function Stars({ stars }: { stars: number }) {
  const { t } = useTranslation();
  return (
    <Text
      style={styles.given}
    >{`${'★'.repeat(stars)}${'☆'.repeat(5 - stars)} ${t('complaints.rating.of', { stars })}`}</Text>
  );
}

const styles = StyleSheet.create({
  field: { gap: 6 },
  label: { fontSize: 14, fontWeight: '500', color: colors.text },
  stars: { flexDirection: 'row', flexWrap: 'wrap', gap: 4 },
  star: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
  sign: { fontSize: 32, color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  error: { color: colors.danger, fontSize: 14 },
  given: { fontSize: 16, color: colors.text },
});
