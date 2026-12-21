'use client';

import { ApiError, describeError, useRequestEmailCode, useVerifyEmailCode, type Me } from '@hsp/shared/api';
import { formatCountdown, useCountdown } from '@hsp/shared/auth';
import { emailCodeSchema, type EmailCodeInput } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/**
 * S-37 (US-6, AC-6.1, 6.3, 6.4): the state of the e-mail address in the profile. "Not confirmed" with "Send code"; after the code was
 * sent a field for the 6 digits; "Confirmed" when the code was right. A 4th code in an hour shows "Please wait" and the time.
 */
export function EmailConfirmSection({ me }: { me: Me }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const request = useRequestEmailCode(client);
  const verify = useVerifyEmailCode(client);
  const countdown = useCountdown();
  const [sent, setSent] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const form = useForm<EmailCodeInput>({ resolver: zodResolver(emailCodeSchema), defaultValues: { code: '' } });
  if (!me.email) return null;

  const waiting = countdown.remaining > 0;

  const send = async () => {
    setFailure(null);
    try {
      await request.mutateAsync();
      setSent(true);
      form.reset({ code: '' });
    } catch (error) {
      if (error instanceof ApiError && error.code === 'RATE_LIMITED') {
        countdown.start(Number(error.details.retryAfterSeconds) || 60);
      } else {
        setFailure(describeError(error, t));
      }
    }
  };

  const submit = form.handleSubmit(async (values) => {
    setFailure(null);
    try {
      await verify.mutateAsync(values.code);
      setSent(false);
    } catch (error) {
      form.reset({ code: '' });
      setFailure(describeError(error, t));
    }
  });

  return (
    <Card data-testid="email-confirm">
      <CardContent className="flex flex-col gap-4">
        <div className="flex flex-wrap items-center gap-3">
          <h2 className="text-lg font-semibold">{t('emailConfirm.label')}</h2>
          <Badge data-testid="email-confirm-status">
            {me.emailConfirmed ? t('emailConfirm.confirmed') : t('emailConfirm.notConfirmed')}
          </Badge>
        </div>
        {me.emailConfirmed ? (
          <p className="text-muted-foreground text-sm">{t('emailConfirm.done')}</p>
        ) : (
          <>
            <p className="text-muted-foreground text-sm">{t('emailConfirm.hint')}</p>
            {failure && <FormAlert>{failure}</FormAlert>}
            {sent && (
              <form onSubmit={submit} noValidate className="flex flex-col gap-3" aria-label={t('emailConfirm.label')}>
                <FormAlert tone="info">{t('emailConfirm.sent')}</FormAlert>
                <TextField
                  id="email-confirm-code"
                  label={t('emailConfirm.codeLabel')}
                  inputMode="numeric"
                  autoComplete="one-time-code"
                  maxLength={6}
                  error={form.formState.errors.code?.message ? t(form.formState.errors.code.message) : undefined}
                  {...form.register('code')}
                />
                <Button type="submit" className="w-fit" disabled={verify.isPending}>
                  {verify.isPending ? t('emailConfirm.confirming') : t('emailConfirm.confirm')}
                </Button>
              </form>
            )}
            <Button
              type="button"
              variant={sent ? 'outline' : 'default'}
              className="w-fit"
              disabled={request.isPending || waiting}
              onClick={() => void send()}
            >
              {waiting
                ? t('emailConfirm.wait', { time: formatCountdown(countdown.remaining) })
                : request.isPending
                  ? t('emailConfirm.sending')
                  : sent
                    ? t('emailConfirm.sendAgain')
                    : t('emailConfirm.sendCode')}
            </Button>
          </>
        )}
      </CardContent>
    </Card>
  );
}
