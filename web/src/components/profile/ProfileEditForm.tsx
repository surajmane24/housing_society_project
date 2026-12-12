'use client';

import { describeError, fieldErrorTexts, useUpdateMe, type Me } from '@hsp/shared/api';
import { profileEditSchema } from '@hsp/shared/validation';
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
import { Card, CardContent } from '@/components/ui/card';

type Values = { name: string; email: string; language: 'en' | 'hi' | 'mr' };

/** S-8, edit part: name, email and language (AC-7.2, 7.4, 7.5). The number, roles and flat are not here on purpose. */
export function ProfileEditForm({ me, onDone }: { me: Me; onDone: () => void }) {
  const { t } = useTranslation();
  const update = useUpdateMe(useHspClient());
  const [failure, setFailure] = useState<string | null>(null);
  const form = useForm<Values>({
    resolver: zodResolver(profileEditSchema),
    defaultValues: { name: me.name, email: me.email ?? '', language: me.language as Values['language'] },
  });
  const errors = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);

  const submit = form.handleSubmit(async (values) => {
    setFailure(null);
    try {
      await update.mutateAsync({
        name: values.name,
        email: values.email,
        language: values.language,
        version: me.version,
      });
      onDone();
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      for (const field of ['name', 'email', 'language'] as const) {
        if (fields[field]) form.setError(field, { message: fields[field] });
      }
      if (Object.keys(fields).length === 0) setFailure(describeError(error, t));
    }
  });

  return (
    <Card>
      <CardContent>
        <form onSubmit={submit} noValidate className="flex flex-col gap-4" aria-label={t('profile.editTitle')}>
          <h2 className="text-lg font-semibold">{t('profile.editTitle')}</h2>
          <TextField
            id="profile-edit-name"
            label={t('profile.name')}
            autoComplete="name"
            error={msg(errors.name?.message)}
            {...form.register('name')}
          />
          <TextField
            id="profile-edit-email"
            label={t('profile.email')}
            hint={t('profile.emailHint')}
            type="email"
            autoComplete="email"
            error={msg(errors.email?.message)}
            {...form.register('email')}
          />
          <FormField id="profile-edit-language" label={t('profile.language')}>
            {(fieldProps) => (
              <LanguageSelect
                id={fieldProps.id}
                label={t('profile.language')}
                value={form.watch('language')}
                onChange={(code) => form.setValue('language', code as Values['language'])}
              />
            )}
          </FormField>
          <p className="text-muted-foreground text-sm">{t('profile.numberHint')}</p>
          {failure && <FormAlert>{failure}</FormAlert>}
          <div className="flex gap-3">
            <Button type="submit" disabled={form.formState.isSubmitting}>
              {form.formState.isSubmitting ? t('profile.saving') : t('profile.save')}
            </Button>
            <Button type="button" variant="outline" onClick={onDone}>
              {t('profile.cancel')}
            </Button>
          </div>
        </form>
      </CardContent>
    </Card>
  );
}
