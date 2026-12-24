import { describeNoticeError, isNoticeGone, isNotLinked } from '@hsp/shared/api';
import { useRouter } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { colors } from '@/theme';

/** AC-10.4: a person whom the committee has not linked to a flat (yet, or not any more). Not an error. */
export function NoticesNotLinked() {
  const { t } = useTranslation();
  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header">
        {t('notices.title')}
      </Text>
      <Text style={styles.text} testID="notices-not-linked">
        {t('errors.NOTICES_NOT_LINKED')}
      </Text>
    </AppScreen>
  );
}

/** Instead of a notice that cannot be shown: withdrawn, expired or unknown (AC-6.6, 10.5), not linked (AC-10.4), or not loaded. */
export function NoticeUnavailable({ error }: { error: unknown }) {
  const { t } = useTranslation();
  const router = useRouter();
  if (isNotLinked(error)) return <NoticesNotLinked />;
  return (
    <AppScreen>
      {isNoticeGone(error) ? (
        <Text style={styles.title} testID="notice-gone">
          {t('notices.notAvailable')}
        </Text>
      ) : (
        <FormAlert>{describeNoticeError(error, t)}</FormAlert>
      )}
      <Button variant="link" label={t('notices.back')} onPress={() => router.push('/notices')} />
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  text: { fontSize: 16, color: colors.text },
});
