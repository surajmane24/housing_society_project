'use client';

import {
  ApiError,
  FAMILY_RELATIONS,
  describeError,
  fieldErrorTexts,
  useAddMyFamily,
  useEndMyFamily,
  useMe,
  useMyFlats,
  type MyFlat,
  type PersonStatus,
} from '@hsp/shared/api';
import { buildInviteText } from '@hsp/shared/auth';
import { formatArea, formatMovedIn } from '@hsp/shared/format';
import { endSchema, myFamilySchema, normalizeMobile } from '@hsp/shared/validation';
import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm, type Resolver } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { useHspClient } from '@/app/providers';
import { EmailAddressField } from '@/components/form/EmailAddressField';
import { FormAlert } from '@/components/form/FormAlert';
import { FormField } from '@/components/form/FormField';
import { NativeSelect } from '@/components/form/NativeSelect';
import { TextField } from '@/components/form/TextField';
import { DateField } from '@/components/households/DateField';
import { PersonStatusBadge } from '@/components/people/PersonStatusBadge';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';

/** S-18: my flats (US-9): one card per current flat with my household; the head (owner or tenant) manages the family. */
export function MyFlatScreen() {
  const { t } = useTranslation();
  const client = useHspClient();
  const flats = useMyFlats(client);
  if (flats.isPending) return <p className="text-muted-foreground">{t('common.loading')}</p>;
  if (!flats.data) {
    return (
      <section className="flex flex-col gap-4">
        <FormAlert>{flats.error ? describeError(flats.error, t) : t('myFlat.loadFailed')}</FormAlert>
        <Button variant="outline" className="self-start" onClick={() => void flats.refetch()}>
          {t('common.tryAgain')}
        </Button>
      </section>
    );
  }
  return (
    <section className="flex flex-col gap-4">
      <h1 className="text-2xl font-semibold">{t('myFlat.title')}</h1>
      {flats.data.length === 0 && <p className="text-muted-foreground">{t('myFlat.empty')}</p>}
      {flats.data.map((f) => (
        <FlatCard key={f.flatId} flat={f} />
      ))}
    </section>
  );
}

function FlatCard({ flat }: { flat: MyFlat }) {
  const { t } = useTranslation();
  const [adding, setAdding] = useState(false);
  const [removing, setRemoving] = useState<MyFlat['household'][number] | null>(null);
  const [invitedName, setInvitedName] = useState<string | null>(null);
  return (
    <Card data-testid={`my-flat-${flat.label}`}>
      <CardContent className="flex flex-col gap-4">
        <div>
          <h2 className="text-xl font-semibold">{t('myFlat.flatTitle', { label: flat.label })}</h2>
          <p className="text-muted-foreground text-sm">
            {t('myFlat.wing', { name: flat.wingName })} ·{' '}
            {t('myFlat.details', {
              type: t(`structure.flatType.${flat.type}`),
              floor: flat.floor,
              area: formatArea(flat.area),
            })}
          </p>
          <p className="mt-1 text-sm">
            {t('myFlat.yourRelation', { relation: t(`households.relation.${flat.myRelation}`).toLowerCase() })}
          </p>
        </div>
        <div>
          <h3 className="mb-2 font-medium">{t('myFlat.household')}</h3>
          <ul className="divide-y">
            {flat.household.map((m) => (
              <li key={m.linkId} className="flex flex-wrap items-baseline gap-x-3 gap-y-1 py-2">
                <span className="font-medium">{m.name}</span>
                {m.primary && <Badge>{t('households.primary')}</Badge>}
                <PersonStatusBadge status={m.memberStatus as PersonStatus} />
                <span className="text-sm">
                  {m.relation === 'FAMILY' && m.familyRelation
                    ? t(`households.familyRelation.${m.familyRelation}`)
                    : t(`households.relation.${m.relation}`)}
                </span>
                <span className="text-muted-foreground text-sm whitespace-nowrap">{m.mobile ?? m.maskedMobile}</span>
                <span className="text-muted-foreground text-sm">{formatMovedIn(m, t('households.before'))}</span>
                {flat.head && m.relation === 'FAMILY' && (
                  <Button
                    size="sm"
                    variant="outline"
                    aria-label={`${t('myFlat.remove')} ${m.name}`}
                    onClick={() => setRemoving(m)}
                  >
                    {t('myFlat.remove')}
                  </Button>
                )}
              </li>
            ))}
          </ul>
          {flat.head && flat.household.every((m) => m.relation !== 'FAMILY') && (
            <p className="text-muted-foreground mt-2 text-sm">{t('myFlat.noFamily')}</p>
          )}
        </div>
        {((flat.primaryOwnerName && flat.myHousehold !== 'OWNER') ||
          (flat.primaryTenantName && flat.myHousehold !== 'TENANT')) && (
          <div data-testid="other-household">
            <h3 className="mb-1 font-medium">{t('myFlat.otherHousehold')}</h3>
            {flat.primaryOwnerName && flat.myHousehold !== 'OWNER' && (
              <p className="text-sm">
                {t('myFlat.primaryOwner', { name: flat.primaryOwnerName, mobile: flat.primaryOwnerMaskedMobile ?? '' })}
              </p>
            )}
            {flat.primaryTenantName && flat.myHousehold !== 'TENANT' && (
              <p className="text-sm">
                {t('myFlat.primaryTenant', {
                  name: flat.primaryTenantName,
                  mobile: flat.primaryTenantMaskedMobile ?? '',
                })}
              </p>
            )}
          </div>
        )}
        {flat.head && !adding && !invitedName && (
          <Button className="self-start" onClick={() => setAdding(true)}>
            {t('myFlat.addFamily')}
          </Button>
        )}
        {adding && (
          <AddFamilyForm
            flat={flat}
            onDone={(name) => {
              setAdding(false);
              setInvitedName(name);
            }}
            onCancel={() => setAdding(false)}
          />
        )}
        {invitedName && <InvitedNote name={invitedName} onClose={() => setInvitedName(null)} />}
        {removing && <RemoveFamilyForm flat={flat} member={removing} onDone={() => setRemoving(null)} />}
      </CardContent>
    </Card>
  );
}

function InvitedNote({ name, onClose }: { name: string; onClose: () => void }) {
  const { t } = useTranslation();
  const me = useMe(useHspClient()).data;
  const [copied, setCopied] = useState(false);
  if (!me) return null;
  const text = buildInviteText(t, { societyName: me.society.name, webAppUrl: me.webAppUrl });
  return (
    <div className="flex flex-col gap-2 rounded-md border p-3" data-testid="my-flat-invited">
      <p>{t('myFlat.added', { name })}</p>
      <p className="bg-secondary rounded-md p-3 text-sm" data-testid="invite-text">
        {text}
      </p>
      <div className="flex gap-3">
        <Button onClick={() => void navigator.clipboard.writeText(text).then(() => setCopied(true))}>
          {t('people.invited.copy')}
        </Button>
        <Button variant="outline" onClick={onClose}>
          {t('households.invited.done')}
        </Button>
      </div>
      {copied && <FormAlert tone="info">{t('people.invited.copied')}</FormAlert>}
    </div>
  );
}

type FamilyValues = { name: string; mobile: string; email: string; familyRelation: string; movedInOn: string };

function AddFamilyForm({
  flat,
  onDone,
  onCancel,
}: {
  flat: MyFlat;
  onDone: (name: string) => void;
  onCancel: () => void;
}) {
  const { t } = useTranslation();
  const add = useAddMyFamily(useHspClient(), flat.flatId);
  const [failure, setFailure] = useState<string | null>(null);
  const form = useForm<FamilyValues>({
    resolver: zodResolver(myFamilySchema()) as unknown as Resolver<FamilyValues>,
    defaultValues: { name: '', mobile: '', email: '', familyRelation: '', movedInOn: '' },
  });
  const e = form.formState.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);
  const submit = form.handleSubmit(async (v) => {
    setFailure(null);
    try {
      await add.mutateAsync({
        name: v.name.trim(),
        mobile: normalizeMobile(v.mobile) ?? v.mobile,
        email: v.email.trim(),
        familyRelation: v.familyRelation as (typeof FAMILY_RELATIONS)[number],
        ...(v.movedInOn ? { movedInOn: v.movedInOn } : {}),
      });
      onDone(v.name.trim());
    } catch (error) {
      const found = fieldErrorTexts(error, t);
      const fields = ['name', 'mobile', 'email', 'familyRelation', 'movedInOn'] as const;
      const shown = fields.filter((f) => found[f]);
      shown.forEach((f) => form.setError(f, { message: found[f] as string }));
      if (shown.length === 0) {
        setFailure(
          error instanceof ApiError && error.code === 'MOBILE_NOT_AVAILABLE'
            ? t('myFlat.numberNotAvailable')
            : describeError(error, t),
        );
      }
    }
  });
  return (
    <form
      onSubmit={submit}
      noValidate
      className="flex flex-col gap-4 rounded-md border p-3"
      aria-label={t('myFlat.addTitle', { label: flat.label })}
    >
      <h3 className="font-medium">{t('myFlat.addTitle', { label: flat.label })}</h3>
      <div className="grid gap-4 sm:grid-cols-2">
        <TextField
          id={`fam-name-${flat.flatId}`}
          label={t('myFlat.name')}
          autoComplete="off"
          error={msg(e.name?.message)}
          {...form.register('name')}
        />
        <TextField
          id={`fam-mobile-${flat.flatId}`}
          label={t('myFlat.mobile')}
          inputMode="tel"
          autoComplete="off"
          error={msg(e.mobile?.message)}
          {...form.register('mobile')}
        />
        <EmailAddressField
          id={`fam-email-${flat.flatId}`}
          audience="resident"
          error={msg(e.email?.message)}
          {...form.register('email')}
        />
        <FormField id={`fam-rel-${flat.flatId}`} label={t('myFlat.relation')} error={msg(e.familyRelation?.message)}>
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
        <DateField
          id={`fam-in-${flat.flatId}`}
          label={t('myFlat.movedInOn')}
          error={msg(e.movedInOn?.message)}
          {...form.register('movedInOn')}
        />
      </div>
      {failure && <FormAlert>{failure}</FormAlert>}
      <div className="flex gap-3">
        <Button type="submit" disabled={form.formState.isSubmitting}>
          {form.formState.isSubmitting ? t('myFlat.saving') : t('myFlat.save')}
        </Button>
        <Button type="button" variant="outline" onClick={onCancel}>
          {t('myFlat.cancel')}
        </Button>
      </div>
    </form>
  );
}

function RemoveFamilyForm({
  flat,
  member,
  onDone,
}: {
  flat: MyFlat;
  member: MyFlat['household'][number];
  onDone: () => void;
}) {
  const { t } = useTranslation();
  const end = useEndMyFamily(useHspClient(), flat.flatId);
  const [failure, setFailure] = useState<string | null>(null);
  const form = useForm<{ date: string }>({ resolver: zodResolver(endSchema()), defaultValues: { date: '' } });
  const submit = form.handleSubmit(async (v) => {
    setFailure(null);
    try {
      await end.mutateAsync({ linkId: member.linkId, date: v.date, version: member.version });
      onDone();
    } catch (error) {
      setFailure(describeError(error, t));
    }
  });
  return (
    <form
      onSubmit={submit}
      noValidate
      className="flex flex-col gap-4 rounded-md border p-3"
      aria-label={t('myFlat.removeTitle', { name: member.name })}
    >
      <h3 className="font-medium">{t('myFlat.removeTitle', { name: member.name })}</h3>
      <p className="text-muted-foreground text-sm">{t('myFlat.removeText')}</p>
      <DateField
        id={`rm-date-${member.linkId}`}
        label={t('myFlat.removeDate')}
        error={form.formState.errors.date?.message ? t(form.formState.errors.date.message) : undefined}
        {...form.register('date')}
      />
      {failure && <FormAlert>{failure}</FormAlert>}
      <div className="flex gap-3">
        <Button type="submit" disabled={form.formState.isSubmitting}>
          {t('myFlat.removeConfirm')}
        </Button>
        <Button type="button" variant="outline" onClick={onDone}>
          {t('myFlat.cancel')}
        </Button>
      </div>
    </form>
  );
}
