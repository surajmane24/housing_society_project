import { describeError, type ComplaintRating, type ResidentComplaint } from '@hsp/shared/api';
import { complaintNumber, complaintStatusText, formatDateTime, removedText } from '@hsp/shared/format';
import { useRouter } from 'expo-router';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { Stars } from '@/components/form/StarRating';
import { AppScreen } from '@/components/layout/AppScreen';
import { PlainLine, PlainText } from '@/components/text/PlainText';
import { colors } from '@/theme';

/** What both views show the same way. It takes only fields that the raiser may see. */
export type SharedFacts = Pick<
  ResidentComplaint,
  'number' | 'title' | 'titleRemovedAt' | 'description' | 'descriptionRemovedAt' | 'status' | 'closedHow'
>;

/** The status as words, the number and the title as the heading of the screen. */
export function ComplaintHead({ complaint: c }: { complaint: SharedFacts }) {
  const { t } = useTranslation();
  return (
    <View style={styles.part}>
      <Text style={styles.status} testID="complaint-status" accessibilityLiveRegion="polite">
        {complaintStatusText(c, t)}
      </Text>
      <Text style={styles.strong}>{complaintNumber(c.number)}</Text>
      {c.titleRemovedAt ? (
        <Text style={styles.gone}>{removedText(c.titleRemovedAt, t)}</Text>
      ) : (
        <PlainLine text={c.title ?? ''} large testID="complaint-title" />
      )}
    </View>
  );
}

/** The description with its line breaks, and under it the photos. */
export function ComplaintDescription({ complaint: c, children }: { complaint: SharedFacts; children?: ReactNode }) {
  const { t } = useTranslation();
  return (
    <View style={styles.card}>
      <Heading text={t('complaints.fields.description')} />
      {c.descriptionRemovedAt ? (
        <Text style={styles.gone}>{removedText(c.descriptionRemovedAt, t)}</Text>
      ) : (
        <PlainText text={c.description ?? ''} testID="complaint-description" />
      )}
      {children}
    </View>
  );
}

export function RatingGiven({ rating }: { rating: ComplaintRating }) {
  const { t } = useTranslation();
  return (
    <View style={styles.card} testID="complaint-rating">
      <Heading text={t('complaints.fields.rating')} />
      <Stars stars={rating.stars} />
      <Text style={styles.muted}>{formatDateTime(rating.ratedAt)}</Text>
      {rating.textRemovedAt ? (
        <Text style={styles.gone}>{removedText(rating.textRemovedAt, t)}</Text>
      ) : rating.text ? (
        <PlainText text={rating.text} />
      ) : null}
    </View>
  );
}

export function Heading({ text }: { text: string }) {
  return (
    <Text style={styles.heading} accessibilityRole="header">
      {text}
    </Text>
  );
}

export function BackButton({ to }: { to: '/my-complaints' | '/complaints' }) {
  const { t } = useTranslation();
  const router = useRouter();
  return (
    <Button
      testID="complaint-back"
      variant="link"
      label={t(to === '/complaints' ? 'complaints.backToAll' : 'complaints.backToMine')}
      onPress={() => router.push(to)}
    />
  );
}

/** Instead of a complaint the person may not see, whatever the reason is (AC-5.12). */
export function ComplaintGone({ backTo }: { backTo: '/my-complaints' | '/complaints' }) {
  const { t } = useTranslation();
  return (
    <AppScreen>
      <Text style={styles.title} testID="complaint-gone">
        {t('complaints.notAvailable')}
      </Text>
      <BackButton to={backTo} />
    </AppScreen>
  );
}

/** The connection or the server failed; it says nothing about whether the complaint exists. */
export function ComplaintNotLoaded({ error, onRetry }: { error: unknown; onRetry: () => void }) {
  const { t } = useTranslation();
  return (
    <AppScreen>
      <FormAlert>{`${t('complaints.loadOneFailed')} ${describeError(error, t)}`}</FormAlert>
      <Button testID="complaint-retry" variant="outline" label={t('common.tryAgain')} onPress={onRetry} />
    </AppScreen>
  );
}

export function ComplaintLoading() {
  const { t } = useTranslation();
  return (
    <AppScreen>
      <Text style={styles.muted} accessibilityRole="progressbar">
        {t('common.loading')}
      </Text>
    </AppScreen>
  );
}

/** AC-2.8: a person whom the committee has not linked to a flat yet. Not an error. */
export function ComplaintsNotLinked() {
  const { t } = useTranslation();
  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header">
        {t('complaints.title')}
      </Text>
      <Text style={styles.text} testID="complaints-not-linked">
        {t('errors.COMPLAINTS_NOT_LINKED')}
      </Text>
    </AppScreen>
  );
}

/** "Reopened 2 times" (AC-9.3), as a row of the details, or nothing. */
export const reopenedRow = (times: number, t: ReturnType<typeof useTranslation>['t']) =>
  times > 0
    ? [
        {
          key: 'reopened',
          label: t('complaints.fields.reopened'),
          value: times === 1 ? t('complaints.reopenedOnce') : t('complaints.reopenedTimes', { times }),
        },
      ]
    : [];

const styles = StyleSheet.create({
  part: { gap: 8, alignItems: 'flex-start' },
  status: {
    backgroundColor: colors.soft,
    color: colors.text,
    fontSize: 14,
    fontWeight: '600',
    borderRadius: 8,
    paddingHorizontal: 8,
    paddingVertical: 4,
  },
  strong: { fontSize: 16, fontWeight: '600', color: colors.text },
  gone: { color: colors.muted, fontSize: 16, fontStyle: 'italic' },
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 16, gap: 12 },
  heading: { fontSize: 18, fontWeight: '600', color: colors.text },
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  text: { fontSize: 16, color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
});
