import { describeError, fieldErrorTexts, useLoginEmailChange, useMe, describeFailedRead } from '@hsp/shared/api';
import { formatCountdown } from '@hsp/shared/auth';
import { emailCodeSchema, newEmailSchema } from '@hsp/shared/validation';
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { EmailAddressField } from '@/components/form/EmailAddressField';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { AppScreen } from '@/components/layout/AppScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

type Flow = ReturnType<typeof useLoginEmailChange>;

/** S-62 (F-025 US-8), the twin of the web screen: a code from the mailbox I have, then one from the mailbox I want. */
export function ChangeEmailScreen() {
  const { t } = useTranslation();
  const router = useRouter();
  const client = useHspClient();
  const me = useMe(client).data;
  const flow = useLoginEmailChange(client);
  const [firstAddress, setFirstAddress] = useState(false);
  if (!me) return null;
  const toProfile = () => router.replace('/profile');
  const back = (
    <Button testID="change-email-back" variant="outline" label={t('changeEmail.back')} onPress={toProfile} />
  );
  const title = <Text style={styles.title}>{t('changeEmail.title')}</Text>;

  if (flow.changedTo) {
    return (
      <AppScreen>
        {title}
        <FormAlert tone="info">{t('changeEmail.doneTitle')}</FormAlert>
        <Text style={styles.text} testID="change-email-done">
          {t('changeEmail.done', { email: flow.changedTo })}
        </Text>
        {firstAddress ? null : <Text style={styles.text}>{t('changeEmail.doneOthers')}</Text>}
        {back}
      </AppScreen>
    );
  }
  if (!flow.state) {
    return (
      <AppScreen>
        {title}
        {flow.loadError ? (
          <>
            <FormAlert>{describeFailedRead(flow.loadError, t, t('changeEmail.loadFailed'))}</FormAlert>
            <Button testID="change-email-retry" variant="outline" label={t('common.tryAgain')} onPress={flow.reload} />
          </>
        ) : (
          <Text style={styles.muted}>{t('common.loading')}</Text>
        )}
      </AppScreen>
    );
  }

  const { step, hasAddress } = flow.state;
  const provingCurrent = step === 'NONE' || step === 'PROVE_CURRENT';
  const leave = async () => {
    if (step === 'NONE' || (await flow.cancel())) toProfile();
  };
  return (
    <AppScreen>
      {title}
      <View style={styles.card}>
        {hasAddress ? (
          <Text style={styles.muted} testID="change-email-step">
            {t('changeEmail.step', { n: provingCurrent ? 1 : 2 })}
          </Text>
        ) : null}
        {provingCurrent ? (
          <ProveCurrent flow={flow} email={me.email ?? ''} sent={step === 'PROVE_CURRENT'} />
        ) : (
          <ProveNew flow={flow} hasAddress={hasAddress} sent={step === 'PROVE_NEW'} onFirst={setFirstAddress} />
        )}
        <Button
          testID="change-email-cancel"
          variant="link"
          label={t('changeEmail.cancel')}
          disabled={flow.busy}
          onPress={() => void leave()}
        />
      </View>
    </AppScreen>
  );
}

function SendAgain({ flow, onPress }: { flow: Flow; onPress: () => void }) {
  const { t } = useTranslation();
  return (
    <Button
      testID="change-email-send-again"
      variant="outline"
      label={
        flow.secondsLeft > 0
          ? t('changeEmail.sendAgainIn', { time: formatCountdown(flow.secondsLeft) })
          : t('changeEmail.sendAgain')
      }
      disabled={flow.busy || flow.secondsLeft > 0}
      onPress={onPress}
    />
  );
}

function CodeField(props: {
  testID: string;
  label: string;
  value: string;
  onChange: (v: string) => void;
  error?: string;
}) {
  return (
    <TextField
      testID={props.testID}
      label={props.label}
      value={props.value}
      onChangeText={props.onChange}
      keyboardType="number-pad"
      maxLength={6}
      autoComplete="one-time-code"
      error={props.error}
    />
  );
}

function ProveCurrent({ flow, email, sent }: { flow: Flow; email: string; sent: boolean }) {
  const { t } = useTranslation();
  const [code, setCode] = useState('');
  const [error, setError] = useState<string | undefined>();
  const submit = async () => {
    const parsed = emailCodeSchema.safeParse({ code });
    setError(parsed.success ? undefined : t('emailConfirm.codeInvalid'));
    if (parsed.success && !(await flow.proveCurrent(parsed.data.code))) setCode('');
  };
  return (
    <>
      <Text style={styles.text}>{t('changeEmail.intro', { email })}</Text>
      {flow.failure !== null ? <FormAlert>{describeError(flow.failure, t)}</FormAlert> : null}
      {sent ? (
        <>
          <FormAlert tone="info">{`${t('changeEmail.sentCurrent')} ${t('changeEmail.validFor')}`}</FormAlert>
          <CodeField
            testID="change-email-current-code"
            label={t('changeEmail.codeCurrent')}
            value={code}
            onChange={setCode}
            {...(error ? { error } : {})}
          />
          <Button
            testID="change-email-continue"
            label={flow.busy ? t('changeEmail.checking') : t('changeEmail.continue')}
            disabled={flow.busy}
            onPress={() => void submit()}
          />
          <SendAgain flow={flow} onPress={() => void flow.start()} />
        </>
      ) : (
        <Button
          testID="change-email-start"
          label={flow.busy ? t('changeEmail.sending') : t('changeEmail.start')}
          disabled={flow.busy}
          onPress={() => void flow.start()}
        />
      )}
      <Text style={styles.muted} testID="lost-mailbox">
        {t('changeEmail.lostMailbox')}
      </Text>
    </>
  );
}

function ProveNew({
  flow,
  hasAddress,
  sent,
  onFirst,
}: {
  flow: Flow;
  hasAddress: boolean;
  sent: boolean;
  onFirst: (first: boolean) => void;
}) {
  const { t } = useTranslation();
  const [email, setEmail] = useState('');
  const [code, setCode] = useState('');
  const [emailError, setEmailError] = useState<string | undefined>();
  const [codeError, setCodeError] = useState<string | undefined>();
  // a refusal by the sharing rules belongs to the address (AC-11.7)
  const refused = fieldErrorTexts(flow.failure, t).email;

  const checkedAddress = () => {
    const parsed = newEmailSchema.safeParse({ email });
    setEmailError(parsed.success ? undefined : t(parsed.error.issues[0]?.message ?? 'validation.email'));
    return parsed.success ? parsed.data.email : null;
  };
  const send = async () => {
    const address = checkedAddress();
    if (!address) return;
    setCode('');
    setCodeError(undefined);
    await flow.sendToNew(address);
  };
  const submit = async () => {
    const address = checkedAddress();
    const parsed = emailCodeSchema.safeParse({ code });
    setCodeError(parsed.success ? undefined : t('emailConfirm.codeInvalid'));
    if (!address || !parsed.success) return;
    onFirst(!hasAddress);
    if (!(await flow.finish(address, parsed.data.code))) setCode('');
  };
  return (
    <>
      {hasAddress ? null : <Text style={styles.text}>{t('changeEmail.introNoAddress')}</Text>}
      <EmailAddressField
        testID="change-email-new"
        audience="self"
        label={t('changeEmail.newAddress')}
        value={email}
        onChangeText={setEmail}
        error={emailError ?? refused}
      />
      {flow.failure !== null && !refused ? <FormAlert>{describeError(flow.failure, t)}</FormAlert> : null}
      {sent ? (
        <>
          <FormAlert tone="info">{`${t('changeEmail.sentNew')} ${t('changeEmail.validFor')}`}</FormAlert>
          <CodeField
            testID="change-email-new-code"
            label={t('changeEmail.codeNew')}
            value={code}
            onChange={setCode}
            {...(codeError ? { error: codeError } : {})}
          />
          <Button
            testID="change-email-finish"
            label={flow.busy ? t('changeEmail.checking') : t('changeEmail.finish')}
            disabled={flow.busy}
            onPress={() => void submit()}
          />
          <SendAgain flow={flow} onPress={() => void send()} />
        </>
      ) : (
        <Button
          testID="change-email-send"
          label={flow.busy ? t('changeEmail.sending') : t('changeEmail.send')}
          disabled={flow.busy}
          onPress={() => void send()}
        />
      )}
      {hasAddress ? <Text style={styles.muted}>{t('changeEmail.otherDevices')}</Text> : null}
    </>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 16, gap: 12 },
  text: { fontSize: 16, color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
});
