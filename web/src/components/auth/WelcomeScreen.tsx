'use client';

import { describeError, fieldErrorTexts, useActivate, useMe } from '@hsp/shared/api';
import { profileSchema } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { LanguageSelect } from '@/components/form/LanguageSelect';
import { TextField } from '@/components/form/TextField';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';

/** S-3: the first login. The person checks the name, chooses the language and reads the privacy note (AC-5.6, Q11). */
export function WelcomeScreen() {
  const client = useHspClient();
  const me = useMe(client).data;
  if (!me) return null;
  return <WelcomeForm me={me} />;
}

function WelcomeForm({ me }: { me: NonNullable<ReturnType<typeof useMe>['data']> }) {
  const { t } = useTranslation();
  const activate = useActivate(useHspClient());
  const [failure, setFailure] = useState<string | null>(null);
  const form = useForm({
    resolver: zodResolver(profileSchema),
    defaultValues: { name: me.name, language: me.language as 'en' | 'hi' | 'mr' },
  });
  const nameError = form.formState.errors.name?.message;

  const submit = form.handleSubmit(async (values) => {
    setFailure(null);
    try {
      await activate.mutateAsync({ ...values, version: me.version });
      // the page guard moves on to the home page once the status is "active"
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      if (fields.name) form.setError('name', { message: fields.name });
      else setFailure(describeError(error, t));
    }
  });

  return (
    <main className="mx-auto flex min-h-screen max-w-md items-center p-4">
      <Card className="w-full">
        <CardHeader>
          <CardTitle className="text-2xl">{t('welcome.title')}</CardTitle>
        </CardHeader>
        <CardContent>
          <form onSubmit={submit} noValidate className="flex flex-col gap-4">
            <p>{t('welcome.intro')}</p>
            <TextField
              id="name"
              label={t('welcome.name')}
              autoComplete="name"
              error={nameError ? t(nameError) : undefined}
              {...form.register('name')}
            />
            <FormField id="language" label={t('welcome.language')}>
              {(fieldProps) => (
                <LanguageSelect
                  id={fieldProps.id}
                  label={t('welcome.language')}
                  value={form.watch('language')}
                  onChange={(code) => form.setValue('language', code as 'en' | 'hi' | 'mr')}
                />
              )}
            </FormField>
            {me.email && (
              <div className="bg-secondary rounded-md p-3 text-sm" data-testid="welcome-email">
                <p className="font-medium">{t('loginEmail.yours')}</p>
                <p className="break-all">{me.email}</p>
                <p>{t('loginEmail.mailboxSelf')}</p>
              </div>
            )}
            <div className="bg-secondary rounded-md p-3 text-sm" data-testid="privacy-note">
              <p className="font-medium">{t('welcome.privacyTitle')}</p>
              <p>{t('welcome.privacy')}</p>
            </div>
            {failure && <FormAlert>{failure}</FormAlert>}
            <Button type="submit" disabled={form.formState.isSubmitting}>
              {form.formState.isSubmitting ? t('welcome.saving') : t('welcome.continue')}
            </Button>
          </form>
        </CardContent>
      </Card>
    </main>
  );
}
