'use client';

import { describeError, fieldErrorTexts, useLoginFlow, type LoginStep } from '@hsp/shared/api';
import { formatCountdown, safeReturnPath } from '@hsp/shared/auth';
import type { LanguageCode } from '@hsp/shared/constants';
import { codeSchema, mobileSchema, normalizeMobile, z } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import { useRouter } from 'next/navigation';
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useAuth, useHspClient, useSessionState } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { LanguageSelect } from '@/components/form/LanguageSelect';
import { TextField } from '@/components/form/TextField';
import { PageLoading } from '@/components/layout/RequireSession';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { detectLanguage, saveLanguage } from '@/lib/i18n';

const mobileForm = z.object({ mobile: mobileSchema });
const codeForm = z.object({ code: codeSchema });

const nextPath = () => safeReturnPath(new URLSearchParams(window.location.search).get('next'));

/** S-1 and S-2: log in with the mobile number and a one-time code (US-1). */
export function LoginScreen() {
  const { t, i18n } = useTranslation();
  const router = useRouter();
  const client = useHspClient();
  const { session, ensureStarted } = useAuth();
  const state = useSessionState();
  const flow = useLoginFlow(client, session, 'WEB');

  useEffect(() => ensureStarted(), [ensureStarted]);
  useEffect(() => {
    void i18n.changeLanguage(detectLanguage());
  }, [i18n]);
  // already signed in (or just logged in): go on to the page that was wanted (E-9, AC-2.3)
  useEffect(() => {
    if (state.status === 'signedIn') router.replace(nextPath());
  }, [state.status, router]);

  if (state.status === 'starting' || state.status === 'signedIn') return <PageLoading />;
  if (state.status === 'unreachable') {
    return (
      <Frame>
        <FormAlert>{t('session.unreachable')}</FormAlert>
        <Button onClick={() => void session.start()}>{t('common.tryAgain')}</Button>
      </Frame>
    );
  }

  return (
    <Frame>
      {state.reason === 'expired' && flow.step.kind === 'mobile' && (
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
      <div className="flex items-center gap-2 pt-2">
        <span className="text-muted-foreground text-sm">{t('login.language')}</span>
        <LanguageSelect
          label={t('login.language')}
          value={i18n.resolvedLanguage ?? 'en'}
          onChange={(code) => {
            saveLanguage(code as LanguageCode);
            void i18n.changeLanguage(code);
          }}
        />
      </div>
    </Frame>
  );
}

function Frame({ children }: { children: React.ReactNode }) {
  const { t } = useTranslation();
  return (
    <main className="mx-auto flex min-h-screen max-w-md items-center p-4">
      <Card className="w-full">
        <CardHeader>
          <CardTitle className="text-2xl">{t('app.name')}</CardTitle>
        </CardHeader>
        <CardContent className="flex flex-col gap-4">{children}</CardContent>
      </Card>
    </main>
  );
}

function MobileStep({ onSubmit }: { onSubmit: (mobile: string) => Promise<void> }) {
  const { t } = useTranslation();
  const form = useForm<z.input<typeof mobileForm>>({
    resolver: zodResolver(mobileForm),
    defaultValues: { mobile: '' },
  });
  const [failure, setFailure] = useState<string | null>(null);
  const errorText = (key?: string) => (key ? t(key) : undefined);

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
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      <h1 className="text-xl font-semibold">{t('login.title')}</h1>
      <TextField
        id="mobile"
        label={t('login.mobileLabel')}
        type="tel"
        inputMode="tel"
        autoComplete="tel-national"
        placeholder="98765 43210"
        error={form.formState.errors.mobile?.message ? errorText(form.formState.errors.mobile.message) : undefined}
        {...form.register('mobile')}
      />
      {failure && <FormAlert>{failure}</FormAlert>}
      <Button type="submit" disabled={form.formState.isSubmitting}>
        {form.formState.isSubmitting ? t('login.sending') : t('login.sendCode')}
      </Button>
      <p data-testid="mail-hint" className="text-muted-foreground text-sm">
        {t('login.help')}
      </p>
    </form>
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
  const codeError = form.formState.errors.code?.message;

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

  const digits = form.register('code', {
    onChange: (event) => {
      event.target.value = event.target.value.replace(/\D/g, '').slice(0, 6);
    },
  });

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-4">
      <h1 className="text-xl font-semibold">{t('code.title')}</h1>
      <p data-testid="code-sent-to">{t('code.sentTo')}</p>
      <p className="text-muted-foreground text-sm">
        <span data-testid="code-number">{t('code.number', { mobile: step.masked })}</span>
        <br />
        <span data-testid="code-valid-for">{t('code.validFor', { minutes: step.validMinutes })}</span>
      </p>
      <FormField id="code" label={t('code.label')} error={codeError ? t(codeError) : undefined}>
        {(fieldProps) => (
          <Input
            {...fieldProps}
            {...digits}
            inputMode="numeric"
            autoComplete="one-time-code"
            maxLength={6}
            placeholder="······"
            className="h-12 text-center font-mono text-2xl tracking-[0.5em]"
          />
        )}
      </FormField>
      {failure && <FormAlert>{failure}</FormAlert>}
      <Button type="submit" disabled={form.formState.isSubmitting}>
        {form.formState.isSubmitting ? t('code.submitting') : t('code.submit')}
      </Button>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <Button variant="outline" size="sm" disabled={secondsLeft > 0 || resending} onClick={() => void sendAgain()}>
          {secondsLeft > 0 ? t('code.resendIn', { time: formatCountdown(secondsLeft) }) : t('code.resend')}
        </Button>
        <Button variant="link" size="sm" onClick={onChangeNumber}>
          {t('code.change')}
        </Button>
      </div>
      <p data-testid="mail-hint" className="text-muted-foreground text-sm">
        {t('login.help')}
      </p>
      <p data-testid="several-codes-hint" className="text-muted-foreground text-sm">
        {t('code.severalCodes')}
      </p>
    </form>
  );
}
