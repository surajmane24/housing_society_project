import { zodResolver } from '@hookform/resolvers/zod';
import { describeError, fieldErrorTexts, useLoginFlow, type LoginStep } from '@hsp/shared/api';
import { formatCountdown } from '@hsp/shared/auth';
import { codeSchema, mobileSchema, normalizeMobile, z } from '@hsp/shared/validation';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { LanguageChoice } from '@/components/form/LanguageChoice';
import { TextField } from '@/components/form/TextField';
import { AppScreen } from '@/components/layout/AppScreen';
import { Loading } from '@/components/layout/Loading';
import { useAuth, useHspClient, useSessionState } from '@/providers';
import { colors } from '@/theme';

const mobileForm = z.object({ mobile: mobileSchema });
const codeForm = z.object({ code: codeSchema });

/** S-1 and S-2: log in with the mobile number and a one-time code (US-1). The same flow as the web screen. */
export function LoginScreen() {
  const { t, i18n } = useTranslation();
  const client = useHspClient();
  const { session } = useAuth();
  const state = useSessionState();
  const flow = useLoginFlow(client, session, 'MOBILE');

  if (state.status === 'starting') return <Loading />;
  return (
    <AppScreen center>
      <Text style={styles.brand}>{t('app.name')}</Text>
      {state.status === 'signedOut' && state.reason === 'expired' && flow.step.kind === 'mobile' && (
        <FormAlert tone="info">{t('login.expired')}</FormAlert>
      )}
      {flow.step.kind === 'mobile' ? (
        <MobileStep onSubmit={flow.askForCode} />
      ) : (
        <CodeStep
          step={flow.step}
          secondsLeft={flow.secondsLeft}
          onSubmitCode={flow.submitCode}
          onSendAgain={flow.sendAgain}
          onChangeNumber={flow.changeNumber}
        />
      )}
      <View style={styles.language}>
        <Text style={styles.muted}>{t('login.language')}</Text>
        <LanguageChoice value={i18n.resolvedLanguage ?? 'en'} onChange={(code) => void i18n.changeLanguage(code)} />
      </View>
    </AppScreen>
  );
}

function MobileStep({ onSubmit }: { onSubmit: (mobile: string) => Promise<void> }) {
  const { t } = useTranslation();
  const form = useForm<z.input<typeof mobileForm>>({
    resolver: zodResolver(mobileForm),
    defaultValues: { mobile: '' },
  });
  const [failure, setFailure] = useState<string | null>(null);
  const message = form.formState.errors.mobile?.message;

  const submit = form.handleSubmit(async ({ mobile }) => {
    setFailure(null);
    try {
      await onSubmit(normalizeMobile(mobile) ?? mobile);
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      if (fields.mobile) form.setError('mobile', { message: fields.mobile });
      else setFailure(describeError(error, t));
    }
  });

  return (
    <View style={styles.form}>
      <Text style={styles.title}>{t('login.title')}</Text>
      <Controller
        control={form.control}
        name="mobile"
        render={({ field }) => (
          <TextField
            testID="mobile-input"
            label={t('login.mobileLabel')}
            value={field.value}
            onChangeText={field.onChange}
            onBlur={field.onBlur}
            keyboardType="phone-pad"
            textContentType="telephoneNumber"
            autoComplete="tel"
            placeholder="98765 43210"
            error={message ? t(message) : undefined}
          />
        )}
      />
      {failure && <FormAlert>{failure}</FormAlert>}
      <Button
        testID="send-code"
        label={form.formState.isSubmitting ? t('login.sending') : t('login.sendCode')}
        disabled={form.formState.isSubmitting}
        onPress={() => void submit()}
      />
      <Text testID="mail-hint" style={styles.muted}>
        {t('login.help')}
      </Text>
    </View>
  );
}

function CodeStep({
  step,
  secondsLeft,
  onSubmitCode,
  onSendAgain,
  onChangeNumber,
}: {
  step: Extract<LoginStep, { kind: 'code' }>;
  secondsLeft: number;
  onSubmitCode: (code: string) => Promise<void>;
  onSendAgain: () => Promise<void>;
  onChangeNumber: () => void;
}) {
  const { t } = useTranslation();
  const form = useForm<z.input<typeof codeForm>>({ resolver: zodResolver(codeForm), defaultValues: { code: '' } });
  const [failure, setFailure] = useState<string | null>(null);
  const [resending, setResending] = useState(false);
  const message = form.formState.errors.code?.message;

  const submit = form.handleSubmit(async ({ code }) => {
    setFailure(null);
    try {
      await onSubmitCode(code);
    } catch (error) {
      setFailure(describeError(error, t));
      form.resetField('code');
    }
  });

  const sendAgain = async () => {
    setFailure(null);
    setResending(true);
    try {
      await onSendAgain();
      form.resetField('code');
    } catch (error) {
      setFailure(describeError(error, t));
    } finally {
      setResending(false);
    }
  };

  return (
    <View style={styles.form}>
      <Text style={styles.title}>{t('code.title')}</Text>
      <Text testID="code-sent-to">{t('code.sentTo')}</Text>
      <View>
        <Text testID="code-number" style={styles.muted}>
          {t('code.number', { mobile: step.masked })}
        </Text>
        <Text testID="code-valid-for" style={styles.muted}>
          {t('code.validFor', { minutes: step.validMinutes })}
        </Text>
      </View>
      <Controller
        control={form.control}
        name="code"
        render={({ field }) => (
          <TextField
            testID="code-input"
            label={t('code.label')}
            value={field.value}
            onChangeText={(text) => field.onChange(text.replace(/\D/g, '').slice(0, 6))}
            onBlur={field.onBlur}
            keyboardType="number-pad"
            textContentType="oneTimeCode"
            autoComplete="one-time-code"
            maxLength={6}
            placeholder="······"
            style={styles.code}
            error={message ? t(message) : undefined}
          />
        )}
      />
      {failure && <FormAlert>{failure}</FormAlert>}
      <Button
        testID="submit-code"
        label={form.formState.isSubmitting ? t('code.submitting') : t('code.submit')}
        disabled={form.formState.isSubmitting}
        onPress={() => void submit()}
      />
      <Button
        testID="send-again"
        variant="outline"
        label={secondsLeft > 0 ? t('code.resendIn', { time: formatCountdown(secondsLeft) }) : t('code.resend')}
        disabled={secondsLeft > 0 || resending}
        onPress={() => void sendAgain()}
      />
      <Button testID="change-number" variant="link" label={t('code.change')} onPress={onChangeNumber} />
      <Text testID="mail-hint" style={styles.hint}>
        {t('login.help')}
      </Text>
      <Text testID="several-codes-hint" style={styles.hint}>
        {t('code.severalCodes')}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  brand: { fontSize: 28, fontWeight: '600', color: colors.text },
  title: { fontSize: 20, fontWeight: '600', color: colors.text },
  form: { gap: 16 },
  muted: { color: colors.muted },
  hint: { color: colors.muted, fontSize: 13 },
  language: { gap: 8, paddingTop: 8 },
  code: { fontSize: 24, letterSpacing: 8, textAlign: 'center' },
});
