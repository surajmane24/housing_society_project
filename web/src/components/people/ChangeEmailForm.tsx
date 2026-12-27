'use client';

import { describeError, fieldErrorTexts, useChangePersonEmail, type PersonDetails } from '@hsp/shared/api';
import { changePersonEmailSchema } from '@hsp/shared/validation';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { EmailAddressField } from '@/components/form/EmailAddressField';
import { FormAlert } from '@/components/form/FormAlert';
import { TickField } from '@/components/form/TickField';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/** S-7 (F-025 US-9): a Society Admin gives somebody another login address. What follows is said above the tick that he must set (AC-9.3). */
export function ChangeEmailForm({ person, onDone }: { person: PersonDetails; onDone: () => void }) {
  const { t } = useTranslation();
  const change = useChangePersonEmail(useHspClient(), person.id);
  const [email, setEmail] = useState('');
  const [confirmed, setConfirmed] = useState(false);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [failure, setFailure] = useState<string | null>(null);

  const submit = async (event: React.FormEvent) => {
    event.preventDefault();
    setFailure(null);
    const parsed = changePersonEmailSchema.safeParse({ email, confirmed });
    if (!parsed.success) {
      setErrors(Object.fromEntries(parsed.error.issues.map((i) => [String(i.path[0]), t(i.message)])));
      return;
    }
    setErrors({});
    try {
      await change.mutateAsync({ ...parsed.data, version: person.version });
      onDone();
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      if (fields.email) setErrors({ email: fields.email });
      else setFailure(describeError(error, t));
    }
  };

  const title = t('personEmail.title', { name: person.name });
  return (
    <Card>
      <CardContent>
        <form
          onSubmit={(event) => void submit(event)}
          noValidate
          className="flex flex-col gap-4"
          aria-label={title}
          data-testid="person-email-form"
        >
          <h2 className="text-lg font-semibold">{title}</h2>
          <EmailAddressField
            id="person-new-email"
            label={t('changeEmail.newAddress')}
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            error={errors.email}
          />
          <FormAlert tone="info">{t('personEmail.text')}</FormAlert>
          <div>
            <TickField
              id="person-email-confirm"
              label={t('personEmail.confirm')}
              checked={confirmed}
              onChange={setConfirmed}
            />
            {errors.confirmed && (
              <p role="alert" className="text-destructive mt-1 text-sm">
                {errors.confirmed}
              </p>
            )}
          </div>
          {failure && <FormAlert>{failure}</FormAlert>}
          <div className="flex flex-wrap gap-3">
            <Button type="submit" disabled={change.isPending}>
              {change.isPending ? t('personEmail.saving') : t('personEmail.save')}
            </Button>
            <Button type="button" variant="outline" onClick={onDone}>
              {t('people.form.cancel')}
            </Button>
          </div>
        </form>
      </CardContent>
    </Card>
  );
}
