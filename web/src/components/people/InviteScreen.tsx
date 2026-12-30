'use client';

import {
  ApiError,
  COMMITTEE_ROLES,
  describeError,
  fieldErrorTexts,
  useInvite,
  useMe,
  type PersonDetails,
} from '@hsp/shared/api';
import { buildInviteText } from '@hsp/shared/auth';
import { inviteSchema, normalizeMobile } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import Link from 'next/link';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { CheckboxGroup } from '@/components/form/CheckboxGroup';
import { EmailAddressField } from '@/components/form/EmailAddressField';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';

type FormValues = { name: string; mobile: string; email: string; roles: (typeof COMMITTEE_ROLES)[number][] };
const EMPTY: FormValues = { name: '', mobile: '', email: '', roles: [] };

/** S-6: invite a person (AC-5.1 to 5.5) with the address for his login codes (F-025 AC-6.1). The system sends nothing: the admin copies the text (Q6). */
export function InviteScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const invite = useInvite(client);
  const [failure, setFailure] = useState<{ text: string; existingId?: string } | null>(null);
  const [created, setCreated] = useState<PersonDetails | null>(null);
  const [copied, setCopied] = useState(false);
  const form = useForm<FormValues>({ resolver: zodResolver(inviteSchema), defaultValues: EMPTY });
  const errors = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);

  const submit = form.handleSubmit(async (values) => {
    setFailure(null);
    try {
      const person = await invite.mutateAsync({
        name: values.name,
        mobile: normalizeMobile(values.mobile) ?? values.mobile,
        email: values.email,
        roles: values.roles,
      });
      setCreated(person);
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      for (const field of ['name', 'mobile', 'email', 'roles'] as const) {
        if (fields[field]) form.setError(field, { message: fields[field] });
      }
      if (Object.keys(fields).length === 0) {
        const existing =
          error instanceof ApiError && error.code === 'MOBILE_IN_USE'
            ? String(error.details.existingPersonId ?? '')
            : '';
        setFailure({ text: describeError(error, t), ...(existing ? { existingId: existing } : {}) });
      }
    }
  });

  if (!me) return null;
  if (created) {
    const text = buildInviteText(t, { societyName: me.society.name, webAppUrl: me.webAppUrl });
    return (
      <section className="flex flex-col gap-4">
        <Card>
          <CardHeader>
            <CardTitle className="text-xl">{t('people.invited.title')}</CardTitle>
          </CardHeader>
          <CardContent className="flex flex-col gap-4">
            <p>{t('people.invited.text', { name: created.name })}</p>
            <div>
              <p className="text-muted-foreground mb-1 text-sm">{t('people.invited.preview')}</p>
              <p className="bg-secondary rounded-md p-3 text-sm" data-testid="invite-text">
                {text}
              </p>
            </div>
            <div className="flex flex-wrap gap-3">
              <Button
                onClick={() => {
                  void navigator.clipboard.writeText(text).then(() => setCopied(true));
                }}
              >
                {t('people.invited.copy')}
              </Button>
              <Button
                variant="outline"
                onClick={() => {
                  setCreated(null);
                  setCopied(false);
                  form.reset(EMPTY);
                }}
              >
                {t('people.invited.another')}
              </Button>
              <Link href="/people" className={buttonVariants({ variant: 'outline' })}>
                {t('people.invited.toList')}
              </Link>
            </div>
            {copied && <FormAlert tone="info">{t('people.invited.copied')}</FormAlert>}
          </CardContent>
        </Card>
      </section>
    );
  }

  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t('people.form.inviteTitle')}</h1>
      <Card>
        <CardContent>
          <form onSubmit={submit} noValidate className="flex flex-col gap-4">
            <TextField
              id="name"
              label={t('people.form.name')}
              autoComplete="off"
              error={msg(errors.name?.message)}
              {...form.register('name')}
            />
            <TextField
              id="mobile"
              label={t('people.form.mobile')}
              hint={t('people.form.mobileHint')}
              inputMode="tel"
              autoComplete="off"
              error={msg(errors.mobile?.message)}
              {...form.register('mobile')}
            />
            <EmailAddressField id="email" error={msg(errors.email?.message)} {...form.register('email')} />
            <Controller
              control={form.control}
              name="roles"
              render={({ field }) => (
                <CheckboxGroup
                  id="roles"
                  legend={t('people.form.roles')}
                  options={COMMITTEE_ROLES.map((r) => ({ value: r, label: t(`roles.${r}`) }))}
                  value={field.value}
                  onChange={(v) => {
                    field.onChange(v);
                    if (form.formState.isSubmitted) void form.trigger('roles');
                  }}
                  error={msg(errors.roles?.message)}
                />
              )}
            />
            <p className="text-muted-foreground text-sm" data-testid="residents-on-flat">
              {t('people.residentsOnFlat')}{' '}
              <Link href="/flats" className="underline underline-offset-4">
                {t('people.goToFlats')}
              </Link>
            </p>
            {failure && (
              <FormAlert>
                {failure.text}{' '}
                {failure.existingId && (
                  <Link href={`/people/${failure.existingId}`} className="underline underline-offset-4">
                    {t('people.details.title')}
                  </Link>
                )}
              </FormAlert>
            )}
            <div className="flex flex-wrap gap-3">
              <Button type="submit" disabled={form.formState.isSubmitting}>
                {form.formState.isSubmitting ? t('people.form.inviting') : t('people.form.invite')}
              </Button>
              <Link href="/people" className={buttonVariants({ variant: 'outline' })}>
                {t('people.form.cancel')}
              </Link>
            </div>
          </form>
        </CardContent>
      </Card>
    </section>
  );
}
