import { ApiError, describeError, useRequestEmailCode, useVerifyEmailCode, type Me } from '@hsp/shared/api';
import { formatCountdown, useCountdown } from '@hsp/shared/auth';
import { emailCodeSchema } from '@hsp/shared/validation';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/**
 * S-37 (US-6, AC-6.1, 6.3, 6.4): the state of the e-mail address in the profile, as on the web. "Not confirmed" with "Send code"; after
 * the code was sent a field for the 6 digits; "Confirmed" when the code was right; a 4th code in an hour shows "Please wait" and the time.
 */
export function EmailConfirmSection({ me }: { me: Me }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const request = useRequestEmailCode(client);
  const verify = useVerifyEmailCode(client);
  const countdown = useCountdown();
  const [sent, setSent] = useState(false);
  const [code, setCode] = useState('');
  const [fieldError, setFieldError] = useState<string | undefined>();
  const [failure, setFailure] = useState<string | null>(null);
  if (!me.email) return null;

  const waiting = countdown.remaining > 0;

  const send = async () => {
    setFailure(null);
    try {
      await request.mutateAsync();
      setSent(true);
      setCode('');
      setFieldError(undefined);
    } catch (error) {
      if (error instanceof ApiError && error.code === 'RATE_LIMITED') {
        countdown.start(Number(error.details.retryAfterSeconds) || 60);
      } else {
        setFailure(describeError(error, t));
      }
    }
  };

  const submit = async () => {
    setFailure(null);
    const parsed = emailCodeSchema.safeParse({ code });
    if (!parsed.success) {
      setFieldError(t(parsed.error.issues[0]?.message ?? 'emailConfirm.codeInvalid'));
      return;
    }
    setFieldError(undefined);
    try {
      await verify.mutateAsync(parsed.data.code);
      setSent(false);
      setCode('');
    } catch (error) {
      setCode('');
      setFailure(describeError(error, t));
    }
  };

  const sendLabel = waiting
    ? t('emailConfirm.wait', { time: formatCountdown(countdown.remaining) })
    : request.isPending
      ? t('emailConfirm.sending')
      : sent
        ? t('emailConfirm.sendAgain')
        : t('emailConfirm.sendCode');

  return (
    <View style={styles.card} testID="email-confirm">
      <Text style={styles.title}>{t('emailConfirm.label')}</Text>
      <Text testID="email-confirm-status" style={styles.status}>
        {me.emailConfirmed ? t('emailConfirm.confirmed') : t('emailConfirm.notConfirmed')}
      </Text>
      {me.emailConfirmed ? (
        <Text style={styles.muted}>{t('emailConfirm.done')}</Text>
      ) : (
        <>
          <Text style={styles.muted}>{t('emailConfirm.hint')}</Text>
          {failure ? <FormAlert>{failure}</FormAlert> : null}
          {sent ? (
            <>
              <FormAlert tone="info">{t('emailConfirm.sent')}</FormAlert>
              <TextField
                testID="email-confirm-code"
                label={t('emailConfirm.codeLabel')}
                value={code}
                onChangeText={setCode}
                keyboardType="number-pad"
                maxLength={6}
                autoComplete="one-time-code"
                error={fieldError}
              />
              <Button
                testID="email-confirm-submit"
                label={verify.isPending ? t('emailConfirm.confirming') : t('emailConfirm.confirm')}
                disabled={verify.isPending}
                onPress={() => void submit()}
              />
            </>
          ) : null}
          <Button
            testID="email-confirm-send"
            variant={sent ? 'outline' : 'primary'}
            label={sendLabel}
            disabled={request.isPending || waiting}
            onPress={() => void send()}
          />
        </>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 16, gap: 12 },
  title: { fontSize: 18, fontWeight: '600', color: colors.text },
  status: { fontSize: 16, fontWeight: '500', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
});
