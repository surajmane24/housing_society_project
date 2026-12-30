'use client';

import { describeError, fieldErrorTexts, useLoginEmailChange, useMe, describeFailedRead } from '@hsp/shared/api';
import { formatCountdown } from '@hsp/shared/auth';
import { emailCodeSchema, newEmailSchema } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { EmailAddressField } from '@/components/form/EmailAddressField';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

type Flow = ReturnType<typeof useLoginEmailChange>;

/** S-62 (F-025 US-8): the address my login codes go to. First a code from the mailbox I have, then one from the mailbox I want. */
export function ChangeEmailScreen() {
  const { t } = useTranslation();
  const router = useRouter();
  const client = useHspClient();
  const me = useMe(client).data;
  const flow = useLoginEmailChange(client);
  const [firstAddress, setFirstAddress] = useState(false);
  if (!me) return null;

  const back = (
    <Link href="/profile" className={buttonVariants({ variant: 'outline', className: 'w-fit' })}>
      {t('changeEmail.back')}
    </Link>
  );
  const frame = (content: React.ReactNode) => (
    <section className="flex max-w-xl flex-col gap-6" data-testid="change-email">
      <h1 className="text-2xl font-semibold">{t('changeEmail.title')}</h1>
      {content}
    </section>
  );

  if (flow.changedTo) {
    return frame(
      <>
        <FormAlert tone="info">
          <strong className="block">{t('changeEmail.doneTitle')}</strong>
          <span className="break-words" data-testid="change-email-done">
            {t('changeEmail.done', { email: flow.changedTo })}
          </span>
          {!firstAddress && <span className="block">{t('changeEmail.doneOthers')}</span>}
        </FormAlert>
        {back}
      </>,
    );
  }
  if (!flow.state) {
    return frame(
      flow.loadError ? (
        <>
          <FormAlert>{describeFailedRead(flow.loadError, t, t('changeEmail.loadFailed'))}</FormAlert>
          <Button variant="outline" className="w-fit" onClick={flow.reload}>
            {t('common.tryAgain')}
          </Button>
        </>
      ) : (
        <p className="text-muted-foreground">{t('common.loading')}</p>
      ),
    );
  }

  const { step, hasAddress } = flow.state;
  const provingCurrent = step === 'NONE' || step === 'PROVE_CURRENT';
  const leave = async () => {
    if (step === 'NONE' || (await flow.cancel())) router.push('/profile');
  };
  return frame(
    <Card>
      <CardContent className="flex flex-col gap-4">
        {hasAddress && (
          <p className="text-muted-foreground text-sm" data-testid="change-email-step">
            {t('changeEmail.step', { n: provingCurrent ? 1 : 2 })}
          </p>
        )}
        {provingCurrent ? (
          <ProveCurrent flow={flow} email={me.email ?? ''} sent={step === 'PROVE_CURRENT'} />
        ) : (
          <ProveNew flow={flow} hasAddress={hasAddress} sent={step === 'PROVE_NEW'} onFirst={setFirstAddress} />
        )}
        <Button type="button" variant="link" className="w-fit px-0" disabled={flow.busy} onClick={() => void leave()}>
          {t('changeEmail.cancel')}
        </Button>
      </CardContent>
    </Card>,
  );
}

function SendAgain({ flow, onPress }: { flow: Flow; onPress: () => void }) {
  const { t } = useTranslation();
  return (
    <Button
      type="button"
      variant="outline"
      className="w-fit"
      disabled={flow.busy || flow.secondsLeft > 0}
      onClick={onPress}
    >
      {flow.secondsLeft > 0
        ? t('changeEmail.sendAgainIn', { time: formatCountdown(flow.secondsLeft) })
        : t('changeEmail.sendAgain')}
    </Button>
  );
}

function ProveCurrent({ flow, email, sent }: { flow: Flow; email: string; sent: boolean }) {
  const { t } = useTranslation();
  const form = useForm({ resolver: zodResolver(emailCodeSchema), defaultValues: { code: '' } });
  const error = form.formState.errors.code?.message;
  const submit = form.handleSubmit(async ({ code }) => {
    if (!(await flow.proveCurrent(code))) form.reset({ code: '' });
  });
  return (
    <>
      <p className="break-words">{t('changeEmail.intro', { email })}</p>
      {flow.failure !== null && <FormAlert>{describeError(flow.failure, t)}</FormAlert>}
      {sent ? (
        <form onSubmit={submit} noValidate className="flex flex-col gap-4">
          <FormAlert tone="info">
            {t('changeEmail.sentCurrent')} {t('changeEmail.validFor')}
          </FormAlert>
          <TextField
            id="change-email-current-code"
            label={t('changeEmail.codeCurrent')}
            inputMode="numeric"
            autoComplete="one-time-code"
            maxLength={6}
            error={error ? t(error) : undefined}
            {...form.register('code')}
          />
          <div className="flex flex-wrap gap-3">
            <Button type="submit" disabled={flow.busy}>
              {flow.busy ? t('changeEmail.checking') : t('changeEmail.continue')}
            </Button>
            <SendAgain flow={flow} onPress={() => void flow.start()} />
          </div>
        </form>
      ) : (
        <Button className="w-fit" disabled={flow.busy} onClick={() => void flow.start()}>
          {flow.busy ? t('changeEmail.sending') : t('changeEmail.start')}
        </Button>
      )}
      <p className="text-muted-foreground text-sm" data-testid="lost-mailbox">
        {t('changeEmail.lostMailbox')}
      </p>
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
  const address = useForm({ resolver: zodResolver(newEmailSchema), defaultValues: { email: '' } });
  const code = useForm({ resolver: zodResolver(emailCodeSchema), defaultValues: { code: '' } });
  // a refusal by the sharing rules belongs to the address (AC-11.7)
  const refused = fieldErrorTexts(flow.failure, t).email;
  const addressError = address.formState.errors.email?.message;
  const codeError = code.formState.errors.code?.message;
  const send = address.handleSubmit(async ({ email }) => {
    code.reset({ code: '' });
    await flow.sendToNew(email);
  });
  const submit = address.handleSubmit(({ email }) =>
    code.handleSubmit(async ({ code: digits }) => {
      onFirst(!hasAddress);
      if (!(await flow.finish(email, digits))) code.reset({ code: '' });
    })(),
  );
  return (
    <>
      {!hasAddress && <p>{t('changeEmail.introNoAddress')}</p>}
      <form onSubmit={send} noValidate className="flex flex-col gap-4">
        <EmailAddressField
          id="change-email-new"
          audience="self"
          label={t('changeEmail.newAddress')}
          error={addressError ? t(addressError) : refused}
          {...address.register('email')}
        />
        {!sent && (
          <Button type="submit" className="w-fit" disabled={flow.busy}>
            {flow.busy ? t('changeEmail.sending') : t('changeEmail.send')}
          </Button>
        )}
      </form>
      {flow.failure !== null && !refused && <FormAlert>{describeError(flow.failure, t)}</FormAlert>}
      {sent && (
        <form
          onSubmit={(event) => {
            event.preventDefault();
            void submit();
          }}
          noValidate
          className="flex flex-col gap-4"
        >
          <FormAlert tone="info">
            {t('changeEmail.sentNew')} {t('changeEmail.validFor')}
          </FormAlert>
          <TextField
            id="change-email-new-code"
            label={t('changeEmail.codeNew')}
            inputMode="numeric"
            autoComplete="one-time-code"
            maxLength={6}
            error={codeError ? t(codeError) : undefined}
            {...code.register('code')}
          />
          <div className="flex flex-wrap gap-3">
            <Button type="submit" disabled={flow.busy}>
              {flow.busy ? t('changeEmail.checking') : t('changeEmail.finish')}
            </Button>
            <SendAgain flow={flow} onPress={() => void send()} />
          </div>
        </form>
      )}
      {hasAddress && <p className="text-muted-foreground text-sm">{t('changeEmail.otherDevices')}</p>}
    </>
  );
}
