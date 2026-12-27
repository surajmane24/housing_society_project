'use client';

import {
  ApiError,
  COMMITTEE_ROLES,
  describeError,
  fieldErrorTexts,
  useChangeMobile,
  useMe,
  usePerson,
  usePersonAction,
  useUpdatePerson,
  type PersonAction,
  type PersonDetails,
} from '@hsp/shared/api';
import { hasPermission } from '@hsp/shared/auth';
import { formatDate, formatDateOnly, formatDateTime, formatMovedIn, residenceText } from '@hsp/shared/format';
import { changeMobileSchema, normalizeMobile, personSchema } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { CheckboxGroup } from '@/components/form/CheckboxGroup';
import { ConfirmDialog } from '@/components/form/ConfirmDialog';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { EmailStateText } from '@/components/people/EmailStateText';
import { ChangeEmailForm } from '@/components/people/ChangeEmailForm';
import { PersonStatusBadge } from '@/components/people/PersonStatusBadge';
import { DetailsRow as Row } from '@/components/list/DetailsList';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/** S-7: one person. Details for everyone who may see people; edit, number change and state changes for a Society Admin. */
export function PersonScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const me = useMe(client).data;
  const person = usePerson(client, id);
  if (!me) return null;
  if (person.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  if (!person.data) {
    return (
      <section className="flex flex-col gap-4">
        <FormAlert>
          {person.error instanceof ApiError && person.error.status !== 404
            ? describeError(person.error, t)
            : t('people.details.loadFailed')}
        </FormAlert>
        <div className="flex gap-3">
          <Button variant="outline" onClick={() => void person.refetch()}>
            {t('common.tryAgain')}
          </Button>
          <Link href="/people" className={buttonVariants({ variant: 'outline' })}>
            {t('people.details.back')}
          </Link>
        </div>
      </section>
    );
  }
  return <PersonView person={person.data} permissions={me.permissions} />;
}

function PersonView({ person, permissions }: { person: PersonDetails; permissions: string[] }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const action = usePersonAction(client, person.id);
  const [editing, setEditing] = useState(false);
  const [changingNumber, setChangingNumber] = useState(false);
  const [changingEmail, setChangingEmail] = useState(false);
  const canEdit = hasPermission(permissions, 'PEOPLE_EDIT');
  const canSetEmail = hasPermission(permissions, 'PEOPLE_LOGIN_EMAIL');
  const canDeactivate = hasPermission(permissions, 'PEOPLE_DEACTIVATE') && !person.self;
  const canInvite = hasPermission(permissions, 'PEOPLE_INVITE');
  const isInvite = person.status === 'INVITED' || person.status === 'INVITE_EXPIRED';

  const run = (kind: PersonAction) => {
    action.mutateAsync({ action: kind, version: person.version }).then(
      () => {
        if (kind === 'cancel') router.push('/people');
      },
      () => undefined, // shown from action.error
    );
  };
  const failure = action.error;
  const name = person.name;

  return (
    <section className="flex flex-col gap-6">
      <div className="flex flex-wrap items-center gap-3">
        <h1 className="text-2xl font-semibold" data-testid="person-name">
          {name}
        </h1>
        <PersonStatusBadge status={person.status} />
        {person.self && <span className="text-muted-foreground text-sm">{t('people.details.self')}</span>}
      </div>

      <Card>
        <CardContent>
          <dl className="grid gap-4 sm:grid-cols-2">
            <Row label={t('people.columns.mobile')} testId="person-mobile">
              {person.mobile ?? person.maskedMobile}
            </Row>
            <Row label={t('loginEmail.label')} testId="person-email">
              {person.email && <span className="block break-all">{person.email}</span>}
              <EmailStateText state={person.emailState} />
              {canSetEmail && person.self && (
                // F-025 AC-9.7: his own address only with a code from his old mailbox
                <span className="text-muted-foreground block text-sm font-normal">
                  {t('personEmail.own')}{' '}
                  <Link href="/profile/email" className="underline underline-offset-4">
                    {t('personEmail.ownLink')}
                  </Link>
                </span>
              )}
            </Row>
            <Row label={t('people.columns.flat')} testId="person-flats">
              {residenceText(person, t) || '—'}
            </Row>
            <Row label={t('people.columns.roles')}>{person.roles.map((r) => t(`roles.${r}`)).join(', ')}</Row>
            <Row label={t('people.columns.invited')}>
              {formatDate(person.invitedAt)}
              {person.invitedByName ? ` · ${t('people.invitedBy', { name: person.invitedByName })}` : ''}
            </Row>
            {person.inviteValidUntil && (
              <Row label={t('people.inviteValidUntil', { date: '' }).trim()}>{formatDate(person.inviteValidUntil)}</Row>
            )}
            <Row label={t('people.firstLogin')}>
              {person.firstLoginAt ? formatDateTime(person.firstLoginAt) : t('people.never')}
            </Row>
            <Row label={t('people.lastLogin')}>
              {person.lastLoginAt ? formatDateTime(person.lastLoginAt) : t('people.never')}
            </Row>
          </dl>
          {!person.mobile && <p className="text-muted-foreground mt-4 text-sm">{t('people.fullNumberHidden')}</p>}
        </CardContent>
      </Card>

      {person.residences.length > 0 && (
        <Card>
          <CardContent>
            <h2 className="mb-3 text-lg font-semibold">{t('people.residences')}</h2>
            <ul className="flex flex-col gap-2" data-testid="person-residences">
              {person.residences.map((r) => (
                <li
                  key={`${r.flatId}-${r.movedInOn ?? r.movedInBefore ?? ''}-${r.movedOutOn ?? ''}`}
                  className="flex flex-wrap items-baseline gap-x-3"
                >
                  <Link href={`/flats/${r.flatId}`} className="font-medium underline-offset-4 hover:underline">
                    {r.label}
                  </Link>
                  <span>{t(`households.relation.${r.relation}`)}</span>
                  <span className="text-muted-foreground text-sm">
                    {formatMovedIn(r, t('households.before'))}
                    {r.movedOutOn
                      ? ` · ${t('people.residencesPast', { date: formatDateOnly(r.movedOutOn) })}`
                      : ` · ${t('people.residencesCurrent')}`}
                  </span>
                </li>
              ))}
            </ul>
          </CardContent>
        </Card>
      )}

      {failure && (
        <FormAlert>
          {failure instanceof ApiError && failure.code === 'CONCURRENT_MODIFICATION' ? (
            <>
              {t('people.stale')}{' '}
              <button type="button" className="underline underline-offset-4" onClick={() => window.location.reload()}>
                {t('people.reload')}
              </button>
            </>
          ) : (
            describeError(failure, t)
          )}
        </FormAlert>
      )}

      <div className="flex flex-wrap gap-3">
        {canEdit && !editing && (
          <Button variant="outline" onClick={() => setEditing(true)}>
            {t('common.edit')}
          </Button>
        )}
        {canEdit && !person.self && !changingNumber && (
          <Button variant="outline" onClick={() => setChangingNumber(true)}>
            {t('people.actions.changeMobile')}
          </Button>
        )}
        {canSetEmail && !person.self && !changingEmail && (
          <Button variant="outline" onClick={() => setChangingEmail(true)}>
            {t('personEmail.change')}
          </Button>
        )}
        {canDeactivate && person.status === 'ACTIVE' && (
          <ConfirmDialog
            trigger={<Button variant="outline">{t('people.actions.deactivate')}</Button>}
            title={t('people.actions.deactivateTitle', { name })}
            description={t('people.actions.deactivateText')}
            confirmLabel={t('people.actions.deactivate')}
            cancelLabel={t('common.cancel')}
            onConfirm={() => run('deactivate')}
          />
        )}
        {canDeactivate && person.status === 'DEACTIVATED' && (
          <ConfirmDialog
            trigger={<Button variant="outline">{t('people.actions.reactivate')}</Button>}
            title={t('people.actions.reactivateTitle', { name })}
            description={t('people.actions.reactivateText')}
            confirmLabel={t('people.actions.reactivate')}
            cancelLabel={t('common.cancel')}
            onConfirm={() => run('reactivate')}
          />
        )}
        {canInvite && isInvite && (
          <>
            <ConfirmDialog
              trigger={<Button variant="outline">{t('people.actions.renew')}</Button>}
              title={t('people.actions.renewTitle', { name })}
              description={t('people.actions.renewText')}
              confirmLabel={t('people.actions.renew')}
              cancelLabel={t('common.cancel')}
              onConfirm={() => run('renew')}
            />
            <ConfirmDialog
              trigger={<Button variant="outline">{t('people.actions.cancelInvite')}</Button>}
              title={t('people.actions.cancelTitle', { name })}
              description={t('people.actions.cancelText')}
              confirmLabel={t('people.actions.cancelInvite')}
              cancelLabel={t('common.cancel')}
              onConfirm={() => run('cancel')}
            />
          </>
        )}
        <Link href="/people" className={buttonVariants({ variant: 'link' })}>
          {t('people.details.back')}
        </Link>
      </div>

      {editing && <EditPersonForm person={person} onDone={() => setEditing(false)} />}
      {changingEmail && <ChangeEmailForm person={person} onDone={() => setChangingEmail(false)} />}
      {changingNumber && <ChangeMobileForm person={person} onDone={() => setChangingNumber(false)} />}
    </section>
  );
}

type EditValues = { name: string; roles: (typeof COMMITTEE_ROLES)[number][] };

const isCommittee = (role: string) => (COMMITTEE_ROLES as readonly string[]).includes(role);

function EditPersonForm({ person, onDone }: { person: PersonDetails; onDone: () => void }) {
  const { t } = useTranslation();
  const update = useUpdatePerson(useHspClient(), person.id);
  const [failure, setFailure] = useState<string | null>(null);
  const form = useForm<EditValues>({
    resolver: zodResolver(personSchema),
    defaultValues: { name: person.name, roles: person.roles.filter((r) => isCommittee(r)) as EditValues['roles'] },
  });
  const errors = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);
  const submit = form.handleSubmit(async (values) => {
    setFailure(null);
    try {
      await update.mutateAsync({ ...values, version: person.version });
      onDone();
    } catch (error) {
      const fields = fieldErrorTexts(error, t);
      for (const field of ['name', 'roles'] as const) {
        if (fields[field]) form.setError(field, { message: fields[field] });
      }
      if (Object.keys(fields).length === 0) setFailure(describeError(error, t));
    }
  });
  return (
    <Card>
      <CardContent>
        <form onSubmit={submit} noValidate className="flex flex-col gap-4" aria-label={t('people.form.editTitle')}>
          <h2 className="text-lg font-semibold">{t('people.form.editTitle')}</h2>
          <TextField
            id="edit-name"
            label={t('people.form.name')}
            error={msg(errors.name?.message)}
            {...form.register('name')}
          />
          <Controller
            control={form.control}
            name="roles"
            render={({ field }) => (
              <CheckboxGroup
                id="edit-roles"
                legend={t('people.form.roles')}
                options={COMMITTEE_ROLES.map((r) => ({ value: r, label: t(`roles.${r}`) }))}
                value={field.value}
                onChange={field.onChange}
                disabled={person.self}
                hint={person.self ? t('errors.OWN_ACCESS') : t('people.residentRolesViaFlat')}
                error={msg(errors.roles?.message)}
              />
            )}
          />
          {failure && <FormAlert>{failure}</FormAlert>}
          <div className="flex gap-3">
            <Button type="submit" disabled={form.formState.isSubmitting}>
              {form.formState.isSubmitting ? t('people.form.saving') : t('people.form.save')}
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

function ChangeMobileForm({ person, onDone }: { person: PersonDetails; onDone: () => void }) {
  const { t } = useTranslation();
  const change = useChangeMobile(useHspClient(), person.id);
  const [failure, setFailure] = useState<string | null>(null);
  const [confirming, setConfirming] = useState(false);
  const form = useForm({ resolver: zodResolver(changeMobileSchema), defaultValues: { mobile: '' } });
  const error = form.formState.errors.mobile?.message;
  const send = async (mobile: string) => {
    setFailure(null);
    try {
      await change.mutateAsync({ mobile: normalizeMobile(mobile) ?? mobile, version: person.version });
      onDone();
    } catch (e) {
      const fields = fieldErrorTexts(e, t);
      if (fields.mobile) form.setError('mobile', { message: fields.mobile });
      else setFailure(describeError(e, t));
    }
  };
  return (
    <Card>
      <CardContent className="flex flex-col gap-4">
        <h2 className="text-lg font-semibold">{t('people.actions.mobileTitle', { name: person.name })}</h2>
        <TextField
          id="new-mobile"
          label={t('people.form.mobile')}
          inputMode="tel"
          autoComplete="off"
          error={error ? t(error) : undefined}
          {...form.register('mobile')}
        />
        {failure && <FormAlert>{failure}</FormAlert>}
        <div className="flex gap-3">
          <Button
            onClick={() => {
              // validate first; the question is asked only for a valid number
              void form.trigger('mobile').then((valid) => valid && setConfirming(true));
            }}
          >
            {t('people.actions.mobileConfirm')}
          </Button>
          <ConfirmDialog
            open={confirming}
            onOpenChange={setConfirming}
            title={t('people.actions.mobileTitle', { name: person.name })}
            description={t('people.actions.mobileText')}
            confirmLabel={t('people.actions.mobileConfirm')}
            cancelLabel={t('common.cancel')}
            onConfirm={() => void form.handleSubmit((v) => send(v.mobile))()}
          />
          <Button type="button" variant="outline" onClick={onDone}>
            {t('people.form.cancel')}
          </Button>
        </div>
      </CardContent>
    </Card>
  );
}
