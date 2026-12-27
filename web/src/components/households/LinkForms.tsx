'use client';

import {
  ApiError,
  FAMILY_RELATIONS,
  POLICE_VERIFICATIONS,
  describeError,
  fieldErrorTexts,
  useAddCoTenant,
  useAddFamily,
  useAddOwner,
  useFlat,
  useMe,
  useMoveOut,
  useStartTenancy,
  useTransfer,
  type FlatDetails,
  type LinkResult,
} from '@hsp/shared/api';
import { buildInviteText } from '@hsp/shared/auth';
import {
  coTenantSchema,
  personEmailPath,
  endSchema,
  familySchema,
  ownerSchema,
  tenancySchema,
  transferSchema,
  type PersonChoiceInput,
} from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useState, type ReactNode } from 'react';
import { Controller, useForm, type FieldValues, type Path, type Resolver, type UseFormReturn } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { AccessLossSummary } from '@/components/households/AccessLossSummary';
import { DateField } from '@/components/households/DateField';
import { PersonPicker } from '@/components/households/PersonPicker';
import { toChoice } from '@/components/households/choice';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

export type LinkFormKind = 'owner' | 'tenancy' | 'coTenant' | 'family' | 'transfer' | 'moveOut';

/**
 * S-14 and S-15: one screen for every form of a household (design 6.2): add an owner, add tenants, add a co-tenant, add a family
 * member, transfer the flat, tenants move out. The flat gives the version that is sent back with the change.
 */
export function LinkFormScreen({ flatId, kind }: { flatId: string; kind: LinkFormKind }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const flat = useFlat(client, flatId);
  if (flat.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  if (!flat.data) {
    return <FormAlert>{flat.error ? describeError(flat.error, t) : t('flats.notFound')}</FormAlert>;
  }
  const f = flat.data;
  switch (kind) {
    case 'owner':
      return <OwnerForm flat={f} />;
    case 'tenancy':
      return <TenancyForm flat={f} />;
    case 'coTenant':
      return <CoTenantForm flat={f} />;
    case 'family':
      return <FamilyForm flat={f} />;
    case 'transfer':
      return <TransferForm flat={f} />;
    case 'moveOut':
      return <MoveOutForm flat={f} />;
  }
}

/** Runs the save, puts the server's field errors on the fields and the rest into one alert. */
function useFormSubmit<V extends FieldValues>(
  form: UseFormReturn<V>,
  fields: readonly string[],
  run: (values: V) => Promise<void>,
) {
  const { t } = useTranslation();
  const [failure, setFailure] = useState<{ text: string; stale: boolean } | null>(null);
  const submit = form.handleSubmit(async (values) => {
    setFailure(null);
    try {
      await run(values);
    } catch (error) {
      const found = fieldErrorTexts(error, t);
      let shown = false;
      for (const name of fields) {
        if (found[name]) {
          form.setError(name as Path<V>, { message: found[name] });
          shown = true;
        }
      }
      for (const [field, text] of Object.entries(found)) {
        const path = personEmailPath(field);
        if (path) {
          form.setError(path as Path<V>, { message: text });
          shown = true;
        }
      }
      if (!shown) {
        setFailure({
          text: describeError(error, t),
          stale: error instanceof ApiError && error.code === 'CONCURRENT_MODIFICATION',
        });
      }
    }
  });
  return { submit, failure, submitting: form.formState.isSubmitting };
}

function Shell({
  title,
  flat,
  onSubmit,
  submitting,
  failure,
  children,
  submitLabel,
}: {
  title: string;
  flat: FlatDetails;
  onSubmit: () => void;
  submitting: boolean;
  failure: { text: string; stale: boolean } | null;
  children: ReactNode;
  submitLabel?: string;
}) {
  const { t } = useTranslation();
  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{title}</h1>
      <Card>
        <CardContent>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              onSubmit();
            }}
            noValidate
            className="flex flex-col gap-4"
            aria-label={title}
          >
            {children}
            {failure && (
              <FormAlert>
                {failure.text}{' '}
                {failure.stale && (
                  <button
                    type="button"
                    className="underline underline-offset-4"
                    onClick={() => window.location.reload()}
                  >
                    {t('households.reload')}
                  </button>
                )}
              </FormAlert>
            )}
            <div className="flex flex-wrap gap-3">
              <Button type="submit" disabled={submitting}>
                {submitting ? t('households.form.saving') : (submitLabel ?? t('households.form.save'))}
              </Button>
              <Link href={`/flats/${flat.id}`} className={buttonVariants({ variant: 'outline' })}>
                {t('households.form.cancel')}
              </Link>
            </div>
          </form>
        </CardContent>
      </Card>
    </section>
  );
}

/** A new person was invited by the link: the admin copies the text and sends it himself (BR-17, Q6). */
function Invited({ flat, name }: { flat: FlatDetails; name: string }) {
  const { t } = useTranslation();
  const me = useMe(useHspClient()).data;
  const [copied, setCopied] = useState(false);
  if (!me) return null;
  const text = buildInviteText(t, { societyName: me.society.name, webAppUrl: me.webAppUrl });
  return (
    <section className="flex flex-col gap-4">
      <Card>
        <CardContent className="flex flex-col gap-4">
          <h1 className="text-xl font-semibold">{t('households.invited.title', { name })}</h1>
          <p>{t('households.invited.text')}</p>
          <p className="bg-secondary rounded-md p-3 text-sm" data-testid="invite-text">
            {text}
          </p>
          <div className="flex flex-wrap gap-3">
            <Button onClick={() => void navigator.clipboard.writeText(text).then(() => setCopied(true))}>
              {t('people.invited.copy')}
            </Button>
            <Link href={`/flats/${flat.id}`} className={buttonVariants({ variant: 'outline' })}>
              {t('households.invited.done')}
            </Link>
          </div>
          {copied && <FormAlert tone="info">{t('people.invited.copied')}</FormAlert>}
        </CardContent>
      </Card>
    </section>
  );
}

/** After a save: back to the flat, or the invitation text when a new person was invited. */
function useAfterSave(flat: FlatDetails) {
  const router = useRouter();
  const [invited, setInvited] = useState<string | null>(null);
  const done = (result?: LinkResult) => {
    if (result?.invited) setInvited(result.link.name);
    else router.push(`/flats/${flat.id}`);
  };
  return { invited, done };
}

const personErrors = (
  errors: {
    person?: {
      message?: string;
      name?: { message?: string };
      mobile?: { message?: string };
      email?: { message?: string };
    };
  },
  t: (k: string) => string,
) => ({
  error: errors.person?.message ? t(errors.person.message) : undefined,
  errors: {
    name: errors.person?.name?.message ? t(errors.person.name.message) : undefined,
    mobile: errors.person?.mobile?.message ? t(errors.person.mobile.message) : undefined,
    email: errors.person?.email?.message ? t(errors.person.email.message) : undefined,
  },
});

type PersonField = { person: PersonChoiceInput };

function PersonController<V extends PersonField & FieldValues>({ form, id }: { form: UseFormReturn<V>; id: string }) {
  const { t } = useTranslation();
  const errors = form.formState.errors as Parameters<typeof personErrors>[0];
  return (
    <Controller
      control={form.control}
      name={'person' as Path<V>}
      render={({ field }) => (
        <PersonPicker
          id={id}
          value={field.value as PersonChoiceInput}
          onChange={field.onChange}
          {...personErrors(errors, t)}
        />
      )}
    />
  );
}

function OwnerForm({ flat }: { flat: FlatDetails }) {
  const { t } = useTranslation();
  const add = useAddOwner(useHspClient(), flat.id);
  const { invited, done } = useAfterSave(flat);
  type V = { person: PersonChoiceInput; ownerSince: string; primary?: boolean | undefined };
  const form = useForm<V>({
    resolver: zodResolver(ownerSchema()),
    defaultValues: { person: {}, ownerSince: '', primary: false },
  });
  const { submit, failure, submitting } = useFormSubmit(form, ['ownerSince', 'person'], async (v) => {
    done(
      await add.mutateAsync({
        person: toChoice(v.person),
        ownerSince: v.ownerSince,
        flatVersion: flat.version,
        ...(v.primary ? { primary: true } : {}),
      }),
    );
  });
  if (invited) return <Invited flat={flat} name={invited} />;
  const e = form.formState.errors;
  return (
    <Shell
      title={t('households.form.ownerTitle', { label: flat.label })}
      flat={flat}
      onSubmit={() => void submit()}
      submitting={submitting}
      failure={failure}
    >
      <PersonController form={form} id="owner-person" />
      <DateField
        id="owner-since"
        label={t('households.form.ownerSince')}
        error={e.ownerSince?.message ? t(e.ownerSince.message) : undefined}
        {...form.register('ownerSince')}
      />
      <label className="flex items-center gap-2 text-sm">
        <input type="checkbox" {...form.register('primary')} />
        {t('households.form.makePrimary')}
      </label>
    </Shell>
  );
}

function PoliceFields({ form }: { form: UseFormReturn<TenancyValues> }) {
  const { t } = useTranslation();
  const e = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);
  return (
    <>
      <div className="grid gap-4 sm:grid-cols-2">
        <DateField
          id="agreement-start"
          label={t('households.form.agreementStart')}
          error={msg(e.agreementStart?.message)}
          {...form.register('agreementStart')}
        />
        <DateField
          id="agreement-end"
          label={t('households.form.agreementEnd')}
          error={msg(e.agreementEnd?.message)}
          {...form.register('agreementEnd')}
        />
      </div>
      <div className="grid gap-4 sm:grid-cols-2">
        <FormField
          id="police"
          label={t('households.form.policeVerification')}
          error={msg(e.policeVerification?.message)}
        >
          {(p) => (
            <NativeSelect {...p} {...form.register('policeVerification')}>
              {POLICE_VERIFICATIONS.map((v) => (
                <option key={v} value={v}>
                  {t(`households.police.${v}`)}
                </option>
              ))}
            </NativeSelect>
          )}
        </FormField>
        <DateField
          id="police-on"
          label={t('households.form.policeVerifiedOn')}
          error={msg(e.policeVerifiedOn?.message)}
          {...form.register('policeVerifiedOn')}
        />
      </div>
    </>
  );
}

type TenancyValues = {
  person: PersonChoiceInput;
  movedInOn: string;
  agreementStart: string;
  agreementEnd: string;
  policeVerification: string;
  policeVerifiedOn: string;
};

function TenancyForm({ flat }: { flat: FlatDetails }) {
  const { t } = useTranslation();
  const start = useStartTenancy(useHspClient(), flat.id);
  const router = useRouter();
  const form = useForm<TenancyValues>({
    resolver: zodResolver(tenancySchema()),
    defaultValues: {
      person: {},
      movedInOn: '',
      agreementStart: '',
      agreementEnd: '',
      policeVerification: 'NOT_RECORDED',
      policeVerifiedOn: '',
    },
  });
  const { submit, failure, submitting } = useFormSubmit(
    form,
    ['movedInOn', 'agreementStart', 'agreementEnd', 'policeVerifiedOn', 'person'],
    async (v) => {
      await start.mutateAsync({
        tenants: [toChoice(v.person)],
        movedInOn: v.movedInOn,
        flatVersion: flat.version,
        ...(v.agreementStart ? { agreementStart: v.agreementStart } : {}),
        ...(v.agreementEnd ? { agreementEnd: v.agreementEnd } : {}),
        policeVerification: v.policeVerification as (typeof POLICE_VERIFICATIONS)[number],
        ...(v.policeVerifiedOn ? { policeVerifiedOn: v.policeVerifiedOn } : {}),
      });
      router.push(`/flats/${flat.id}`);
    },
  );
  const e = form.formState.errors;
  return (
    <Shell
      title={t('households.form.tenancyTitle', { label: flat.label })}
      flat={flat}
      onSubmit={() => void submit()}
      submitting={submitting}
      failure={failure}
    >
      <PersonController form={form} id="tenant-person" />
      <DateField
        id="moved-in"
        label={t('households.form.movedInOn')}
        error={e.movedInOn?.message ? t(e.movedInOn.message) : undefined}
        {...form.register('movedInOn')}
      />
      <PoliceFields form={form} />
    </Shell>
  );
}

function CoTenantForm({ flat }: { flat: FlatDetails }) {
  const { t } = useTranslation();
  const tenancy = flat.tenantHousehold;
  const add = useAddCoTenant(useHspClient(), flat.id, tenancy?.tenancyId ?? '');
  const { invited, done } = useAfterSave(flat);
  type V = { person: PersonChoiceInput; movedInOn: string };
  const form = useForm<V>({ resolver: zodResolver(coTenantSchema()), defaultValues: { person: {}, movedInOn: '' } });
  const { submit, failure, submitting } = useFormSubmit(form, ['movedInOn', 'person'], async (v) => {
    done(await add.mutateAsync({ person: toChoice(v.person), movedInOn: v.movedInOn, version: tenancy?.version ?? 0 }));
  });
  if (invited) return <Invited flat={flat} name={invited} />;
  if (!tenancy) return <FormAlert>{t('households.noTenancy')}</FormAlert>;
  const e = form.formState.errors;
  return (
    <Shell
      title={t('households.form.coTenantTitle', { label: flat.label })}
      flat={flat}
      onSubmit={() => void submit()}
      submitting={submitting}
      failure={failure}
    >
      <PersonController form={form} id="cotenant-person" />
      <DateField
        id="moved-in"
        label={t('households.form.movedInOn')}
        error={e.movedInOn?.message ? t(e.movedInOn.message) : undefined}
        {...form.register('movedInOn')}
      />
    </Shell>
  );
}

function FamilyForm({ flat }: { flat: FlatDetails }) {
  const { t } = useTranslation();
  const add = useAddFamily(useHspClient(), flat.id);
  const { invited, done } = useAfterSave(flat);
  type V = { person: PersonChoiceInput; household: string; familyRelation: string; movedInOn: string };
  const form = useForm<V>({
    resolver: zodResolver(familySchema()) as unknown as Resolver<V>,
    defaultValues: { person: {}, household: 'OWNER', familyRelation: '', movedInOn: '' },
  });
  const { submit, failure, submitting } = useFormSubmit(
    form,
    ['familyRelation', 'household', 'movedInOn', 'person'],
    async (v) => {
      done(
        await add.mutateAsync({
          person: toChoice(v.person),
          household: v.household as 'OWNER' | 'TENANT',
          familyRelation: v.familyRelation as (typeof FAMILY_RELATIONS)[number],
          ...(v.movedInOn ? { movedInOn: v.movedInOn } : {}),
        }),
      );
    },
  );
  if (invited) return <Invited flat={flat} name={invited} />;
  const e = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);
  return (
    <Shell
      title={t('households.form.familyTitle', { label: flat.label })}
      flat={flat}
      onSubmit={() => void submit()}
      submitting={submitting}
      failure={failure}
    >
      <PersonController form={form} id="family-person" />
      <div className="grid gap-4 sm:grid-cols-2">
        <FormField id="family-household" label={t('households.form.household')} error={msg(e.household?.message)}>
          {(p) => (
            <NativeSelect {...p} {...form.register('household')}>
              <option value="OWNER">{t('households.form.householdOwner')}</option>
              {flat.tenantHousehold && <option value="TENANT">{t('households.form.householdTenant')}</option>}
            </NativeSelect>
          )}
        </FormField>
        <FormField
          id="family-relation"
          label={t('households.form.familyRelation')}
          error={msg(e.familyRelation?.message)}
        >
          {(p) => (
            <NativeSelect {...p} {...form.register('familyRelation')}>
              <option value="">{t('households.form.chooseRelation')}</option>
              {FAMILY_RELATIONS.map((r) => (
                <option key={r} value={r}>
                  {t(`households.familyRelation.${r}`)}
                </option>
              ))}
            </NativeSelect>
          )}
        </FormField>
      </div>
      <DateField
        id="moved-in"
        label={t('households.form.movedInOn')}
        error={msg(e.movedInOn?.message)}
        {...form.register('movedInOn')}
      />
    </Shell>
  );
}

function TransferForm({ flat }: { flat: FlatDetails }) {
  const { t } = useTranslation();
  const transfer = useTransfer(useHspClient(), flat.id);
  const router = useRouter();
  type V = { date: string; newOwners: PersonChoiceInput[] };
  const form = useForm<V>({ resolver: zodResolver(transferSchema()), defaultValues: { date: '', newOwners: [{}] } });
  const { submit, failure, submitting } = useFormSubmit(form, ['date', 'newOwners'], async (v) => {
    await transfer.mutateAsync({ date: v.date, newOwners: v.newOwners.map(toChoice), flatVersion: flat.version });
    router.push(`/flats/${flat.id}`);
  });
  const e = form.formState.errors;
  const owners = form.watch('newOwners');
  return (
    <Shell
      title={t('households.form.transferTitle', { label: flat.label })}
      flat={flat}
      onSubmit={() => void submit()}
      submitting={submitting}
      failure={failure}
      submitLabel={t('households.form.confirm')}
    >
      <DateField
        id="transfer-date"
        label={t('households.form.transferDate')}
        error={e.date?.message ? t(e.date.message) : undefined}
        {...form.register('date')}
      />
      <h2 className="text-lg font-semibold">{t('households.form.newOwners')}</h2>
      {owners.map((owner, index) => {
        const slot = e.newOwners?.[index] as Parameters<typeof personErrors>[0]['person'] | undefined;
        return (
          <div key={index} className="flex flex-col gap-2 rounded-md border p-3">
            <PersonPicker
              id={`new-owner-${index}`}
              value={owner}
              onChange={(next) =>
                form.setValue(`newOwners.${index}`, next, { shouldValidate: form.formState.isSubmitted })
              }
              {...personErrors({ person: slot }, t)}
            />
            {owners.length > 1 && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="self-start"
                onClick={() =>
                  form.setValue(
                    'newOwners',
                    owners.filter((_, i) => i !== index),
                  )
                }
              >
                {t('households.form.removePerson')}
              </Button>
            )}
          </div>
        );
      })}
      <Button
        type="button"
        variant="outline"
        className="self-start"
        onClick={() => form.setValue('newOwners', [...owners, {}])}
      >
        {t('households.form.addAnotherOwner')}
      </Button>
      <AccessLossSummary
        flatId={flat.id}
        input={{ scope: 'OWNER_HOUSEHOLD', newOwnerIds: owners.flatMap((o) => (o.memberId ? [o.memberId] : [])) }}
      />
    </Shell>
  );
}

function MoveOutForm({ flat }: { flat: FlatDetails }) {
  const { t } = useTranslation();
  const tenancy = flat.tenantHousehold;
  const move = useMoveOut(useHspClient(), flat.id, tenancy?.tenancyId ?? '');
  const router = useRouter();
  const form = useForm<{ date: string }>({ resolver: zodResolver(endSchema()), defaultValues: { date: '' } });
  const { submit, failure, submitting } = useFormSubmit(form, ['date'], async (v) => {
    await move.mutateAsync({ date: v.date, version: tenancy?.version ?? 0 });
    router.push(`/flats/${flat.id}`);
  });
  if (!tenancy) return <FormAlert>{t('households.noTenancy')}</FormAlert>;
  const e = form.formState.errors;
  return (
    <Shell
      title={t('households.form.moveOutTitle', { label: flat.label })}
      flat={flat}
      onSubmit={() => void submit()}
      submitting={submitting}
      failure={failure}
      submitLabel={t('households.form.confirm')}
    >
      <DateField
        id="move-out-date"
        label={t('households.form.moveOutDate')}
        error={e.date?.message ? t(e.date.message) : undefined}
        {...form.register('date')}
      />
      <AccessLossSummary flatId={flat.id} input={{ scope: 'TENANT_HOUSEHOLD' }} />
    </Shell>
  );
}
