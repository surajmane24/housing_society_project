import { ApiError, describeError, useSendTestNotification } from '@hsp/shared/api';
import { formatWait } from '@hsp/shared/format';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** S-36 on the phone (US-12): "Send me a test message" and what became of it per Channel (AC-12.1 to AC-12.3). */
export function TestMessageSection() {
  const { t } = useTranslation();
  const send = useSendTestNotification(useHspClient());
  const error = send.error;
  const limited = error instanceof ApiError && error.code === 'RATE_LIMITED';
  const wait = limited ? Number(error.details.retryAfterSeconds ?? 60) : 0;
  return (
    <View style={styles.box} testID="test-message">
      <Text style={styles.muted}>{t('testMessage.intro')}</Text>
      <Button
        testID="send-test-message"
        variant="outline"
        label={send.isPending ? t('testMessage.sending') : t('testMessage.button')}
        disabled={send.isPending}
        onPress={() => send.mutate()}
      />
      {limited ? <FormAlert>{t('testMessage.limit', { wait: formatWait(wait, t) })}</FormAlert> : null}
      {error && !limited ? <FormAlert>{describeError(error, t) || t('testMessage.failed')}</FormAlert> : null}
      {send.data ? (
        <View style={styles.results} testID="test-message-results">
          <Text style={styles.heading}>{t('testMessage.resultTitle')}</Text>
          {send.data.results.map((r) => (
            <Text key={r.channel} style={styles.line}>
              {t(`testMessage.channel.${r.channel}`)}: {t(`testMessage.status.${r.status}`)}
              {r.reason ? ` (${t(`deliveryReason.${r.reason}`)})` : ''}
            </Text>
          ))}
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  box: { gap: 8, borderTopWidth: 1, borderTopColor: colors.border, paddingTop: 12 },
  results: { gap: 4 },
  heading: { fontSize: 14, fontWeight: '600', color: colors.text },
  line: { fontSize: 14, color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
});
