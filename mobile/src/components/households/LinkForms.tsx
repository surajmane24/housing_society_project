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
  toChoice,
  transferSchema,
  type PersonChoiceInput,
} from '@hsp/shared/validation';
import { useRouter } from 'expo-router';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Share, StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { ChoiceField } from '@/components/form/ChoiceField';
import { FormAlert } from '@/components/form/FormAlert';
import { AccessLossSummary } from '@/components/households/AccessLossSummary';
import { DateField } from '@/components/households/DateField';
import { PersonPicker } from '@/components/households/PersonPicker';
import { useSimpleForm } from '@/components/households/useSimpleForm';
import { AppScreen } from '@/components/layout/AppScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

export type LinkFormKind = 'owner' | 'tenancy' | 'coTenant' | 'family' | 'transfer' | 'moveOut';

/**
 * S-14 and S-15 on the phone: one screen for every form of a household (add an owner, add tenants, add a co-tenant, add a family
 * member, transfer the flat, tenants move out). The flat gives the version that is sent back with the change.
 */
export function LinkFormScreen({ flatId, kind }: { flatId: string; kind: LinkFormKind }) {
  const { t } = useTranslation();
  const flat = useFlat(useHspClient(), flatId);
  if (flat.isPending) {
    return (
      <AppScreen>
        <Text style={styles.muted}>{t('common.loading')}</Text>
      </AppScreen>
    );
  }
  if (!flat.data) {
    return (
      <AppScreen>
        <FormAlert>{flat.error ? describeError(flat.error, t) : t('flats.notFound')}</FormAlert>
      </AppScreen>
    );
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

/** The save with the server's field errors on the fields and the rest in one alert. */
function useSave<V extends Record<string, unknown>>(
  form: ReturnType<typeof useSimpleForm<V>>,
  fields: readonly string[],
  run: (values: V) => Promise<void>,
) {
  const { t } = useTranslation();
  const [failure, setFailure] = useState<{ text: string; stale: boolean } | null>(null);
  const [saving, setSaving] = useState(false);
  const submit = async () => {
    const values = form.validate();
    if (!values) return;
    setFailure(null);
    setSaving(true);
    try {
      await run(values);
    } catch (error) {
      const found = fieldErrorTexts(error, t);
      const shown = Object.fromEntries(fields.filter((f) => found[f]).map((f) => [f, found[f] as string]));
      for (const [field, text] of Object.entries(found)) {
        const path = personEmailPath(field);
        if (path) shown[path] = text;
      }
      if (Object.keys(shown).length > 0) form.fail(shown);
      else
        setFailure({
          text: describeError(error, t),
          stale: error instanceof ApiError && error.code === 'CONCURRENT_MODIFICATION',
        });
    } finally {
      setSaving(false);
    }
  };
  return { submit, failure, saving };
}

function Shell({
  title,
  flat,
  onSubmit,
  saving,
  failure,
  children,
  submitLabel,
}: {
  title: string;
  flat: FlatDetails;
  onSubmit: () => void;
  saving: boolean;
  failure: { text: string; stale: boolean } | null;
  children: ReactNode;
  submitLabel?: string;
}) {
  const { t } = useTranslation();
  const router = useRouter();
  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header">
        {title}
      </Text>
      {children}
      {failure ? <FormAlert>{failure.text}</FormAlert> : null}
      <Button
        testID="form-submit"
        label={saving ? t('households.form.saving') : (submitLabel ?? t('households.form.save'))}
        disabled={saving}
        onPress={onSubmit}
      />
      <Button
        testID="form-cancel"
        variant="outline"
        label={t('households.form.cancel')}
        onPress={() => router.replace(`/flats/${flat.id}`)}
      />
    </AppScreen>
  );
}

function Invited({ flat, name }: { flat: FlatDetails; name: string }) {
  const { t } = useTranslation();
  const router = useRouter();
  const me = useMe(useHspClient()).data;
  const [shared, setShared] = useState(false);
  if (!me) return null;
  const text = buildInviteText(t, { societyName: me.society.name, webAppUrl: me.webAppUrl });
  return (
    <AppScreen>
      <Text style={styles.title} testID="invite-saved">
        {t('households.invited.title', { name })}
      </Text>
      <Text>{t('households.invited.text')}</Text>
      <Text style={styles.preview} testID="invite-text">
        {text}
      </Text>
      {shared ? <FormAlert tone="info">{t('people.invited.copied')}</FormAlert> : null}
      <Button
        testID="invite-share"
        label={t('people.invited.copy')}
        onPress={() => void Share.share({ message: text }).then((r) => setShared(r.action === Share.sharedAction))}
      />
      <Button
        testID="invite-done"
        variant="outline"
        label={t('households.invited.done')}
        onPress={() => router.replace(`/flats/${flat.id}`)}
      />
    </AppScreen>
  );
}

function useAfterSave(flat: FlatDetails) {
  const router = useRouter();
  const [invited, setInvited] = useState<string | null>(null);
  const done = (result?: LinkResult) => {
    if (result?.invited) setInvited(result.link.name);
    else router.replace(`/flats/${flat.id}`);
  };
  return { invited, done };
}

const msg = (t: (k: string) => string, m?: string) => (m ? t(m) : undefined);

function personProps(errors: Record<string, string>, prefix: string, t: (k: string) => string) {
  return {
    error: msg(t, errors[prefix]),
    errors: {
      name: msg(t, errors[`${prefix}.name`]),
      mobile: msg(t, errors[`${prefix}.mobile`]),
      email: msg(t, errors[`${prefix}.email`]),
    },
  };
}

function OwnerForm({ flat }: { flat: FlatDetails }) {
  const { t } = useTranslation();
  const add = useAddOwner(useHspClient(), flat.id);
  const { invited, done } = useAfterSave(flat);
  const form = useSimpleForm(ownerSchema(), { person: {} as PersonChoiceInput, ownerSince: '' });
  const { submit, failure, saving } = useSave(form, ['ownerSince', 'person'], async (v) => {
    done(await add.mutateAsync({ person: toChoice(v.person), ownerSince: v.ownerSince, flatVersion: flat.version }));
  });
  if (invited) return <Invited flat={flat} name={invited} />;
  return (
    <Shell
      title={t('households.form.ownerTitle', { label: flat.label })}
      flat={flat}
      onSubmit={() => void submit()}
      saving={saving}
      failure={failure}
    >
      <PersonPicker
        testID="owner-person"
        value={form.values.person}
        onChange={(p) => form.set('person', p)}
        {...personProps(form.errors, 'person', t)}
      />
      <DateField
        testID="owner-since"
        label={t('households.form.ownerSince')}
        value={form.values.ownerSince}
        onChange={(v) => form.set('ownerSince', v)}
        error={msg(t, form.errors.ownerSince)}
      />
    </Shell>
  );
}

function TenancyForm({ flat }: { flat: FlatDetails }) {
  const { t } = useTranslation();
  const start = useStartTenancy(useHspClient(), flat.id);
  const router = useRouter();
  const form = useSimpleForm(tenancySchema(), {
    person: {} as PersonChoiceInput,
    movedInOn: '',
    agreementStart: '',
    agreementEnd: '',
    policeVerification: 'NOT_RECORDED',
    policeVerifiedOn: '',
  });
  const { submit, failure, saving } = useSave(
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
      router.replace(`/flats/${flat.id}`);
    },
  );
  const e = form.errors;
  return (
    <Shell
      title={t('households.form.tenancyTitle', { label: flat.label })}
      flat={flat}
      onSubmit={() => void submit()}
      saving={saving}
      failure={failure}
    >
      <PersonPicker
        testID="tenant-person"
        value={form.values.person}
        onChange={(p) => form.set('person', p)}
        {...personProps(e, 'person', t)}
      />
      <DateField
        testID="moved-in"
        label={t('households.form.movedInOn')}
        value={form.values.movedInOn}
        onChange={(v) => form.set('movedInOn', v)}
        error={msg(t, e.movedInOn)}
      />
      <DateField
        testID="agreement-start"
        label={t('households.form.agreementStart')}
        value={form.values.agreementStart}
        onChange={(v) => form.set('agreementStart', v)}
        error={msg(t, e.agreementStart)}
      />
      <DateField
        testID="agreement-end"
        label={t('households.form.agreementEnd')}
        value={form.values.agreementEnd}
        onChange={(v) => form.set('agreementEnd', v)}
        error={msg(t, e.agreementEnd)}
      />
      <ChoiceField
        testID="police"
        label={t('households.form.policeVerification')}
        options={POLICE_VERIFICATIONS.map((p) => ({ value: p, label: t(`households.police.${p}`) }))}
        value={form.values.policeVerification}
        onChange={(v) => form.set('policeVerification', v)}
        changeLabel={t('households.picker.change')}
        chooseLabel={t('households.form.chooseRelation')}
      />
      <DateField
        testID="police-on"
        label={t('households.form.policeVerifiedOn')}
        value={form.values.policeVerifiedOn}
        onChange={(v) => form.set('policeVerifiedOn', v)}
        error={msg(t, e.policeVerifiedOn)}
      />
    </Shell>
  );
}

function CoTenantForm({ flat }: { flat: FlatDetails }) {
  const { t } = useTranslation();
  const tenancy = flat.tenantHousehold;
  const add = useAddCoTenant(useHspClient(), flat.id, tenancy?.tenancyId ?? '');
  const { invited, done } = useAfterSave(flat);
  const form = useSimpleForm(coTenantSchema(), { person: {} as PersonChoiceInput, movedInOn: '' });
  const { submit, failure, saving } = useSave(form, ['movedInOn', 'person'], async (v) => {
    done(await add.mutateAsync({ person: toChoice(v.person), movedInOn: v.movedInOn, version: tenancy?.version ?? 0 }));
  });
  if (invited) return <Invited flat={flat} name={invited} />;
  if (!tenancy) {
    return (
      <AppScreen>
        <FormAlert>{t('households.noTenancy')}</FormAlert>
      </AppScreen>
    );
  }
  return (
    <Shell
      title={t('households.form.coTenantTitle', { label: flat.label })}
      flat={flat}
      onSubmit={() => void submit()}
      saving={saving}
      failure={failure}
    >
      <PersonPicker
        testID="cotenant-person"
        value={form.values.person}
        onChange={(p) => form.set('person', p)}
        {...personProps(form.errors, 'person', t)}
      />
      <DateField
        testID="moved-in"
        label={t('households.form.movedInOn')}
        value={form.values.movedInOn}
        onChange={(v) => form.set('movedInOn', v)}
        error={msg(t, form.errors.movedInOn)}
      />
    </Shell>
  );
}

function FamilyForm({ flat }: { flat: FlatDetails }) {
  const { t } = useTranslation();
  const add = useAddFamily(useHspClient(), flat.id);
  const { invited, done } = useAfterSave(flat);
  const form = useSimpleForm(familySchema(), {
    person: {} as PersonChoiceInput,
    household: 'OWNER',
    familyRelation: '',
    movedInOn: '',
  });
  const { submit, failure, saving } = useSave(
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
  const e = form.errors;
  const households = [
    { value: 'OWNER', label: t('households.form.householdOwner') },
    ...(flat.tenantHousehold ? [{ value: 'TENANT', label: t('households.form.householdTenant') }] : []),
  ];
  return (
    <Shell
      title={t('households.form.familyTitle', { label: flat.label })}
      flat={flat}
      onSubmit={() => void submit()}
      saving={saving}
      failure={failure}
    >
      <PersonPicker
        testID="family-person"
        value={form.values.person}
        onChange={(p) => form.set('person', p)}
        {...personProps(e, 'person', t)}
      />
      <ChoiceField
        testID="family-household"
        label={t('households.form.household')}
        options={households}
        value={form.values.household}
        onChange={(v) => form.set('household', v)}
        changeLabel={t('households.picker.change')}
        chooseLabel={t('households.form.chooseRelation')}
      />
      <ChoiceField
        testID="family-relation"
        label={t('households.form.familyRelation')}
        options={FAMILY_RELATIONS.map((r) => ({ value: r, label: t(`households.familyRelation.${r}`) }))}
        value={form.values.familyRelation}
        onChange={(v) => form.set('familyRelation', v)}
        error={msg(t, e.familyRelation)}
        changeLabel={t('households.picker.change')}
        chooseLabel={t('households.form.chooseRelation')}
      />
      <DateField
        testID="moved-in"
        label={t('households.form.movedInOn')}
        value={form.values.movedInOn}
        onChange={(v) => form.set('movedInOn', v)}
        error={msg(t, e.movedInOn)}
      />
    </Shell>
  );
}

function TransferForm({ flat }: { flat: FlatDetails }) {
  const { t } = useTranslation();
  const transfer = useTransfer(useHspClient(), flat.id);
  const router = useRouter();
  const form = useSimpleForm(transferSchema(), { date: '', newOwners: [{}] as PersonChoiceInput[] });
  const { submit, failure, saving } = useSave(form, ['date', 'newOwners'], async (v) => {
    await transfer.mutateAsync({ date: v.date, newOwners: v.newOwners.map(toChoice), flatVersion: flat.version });
    router.replace(`/flats/${flat.id}`);
  });
  const owners = form.values.newOwners;
  return (
    <Shell
      title={t('households.form.transferTitle', { label: flat.label })}
      flat={flat}
      onSubmit={() => void submit()}
      saving={saving}
      failure={failure}
      submitLabel={t('households.form.confirm')}
    >
      <DateField
        testID="transfer-date"
        label={t('households.form.transferDate')}
        value={form.values.date}
        onChange={(v) => form.set('date', v)}
        error={msg(t, form.errors.date)}
      />
      <Text style={styles.subtitle}>{t('households.form.newOwners')}</Text>
      {owners.map((owner, index) => (
        <View key={index} style={styles.slot}>
          <PersonPicker
            testID={`new-owner-${index}`}
            value={owner}
            onChange={(p) =>
              form.set(
                'newOwners',
                owners.map((o, i) => (i === index ? p : o)),
              )
            }
            {...personProps(form.errors, `newOwners.${index}`, t)}
          />
          {owners.length > 1 ? (
            <Button
              testID={`new-owner-${index}-remove`}
              variant="outline"
              label={t('households.form.removePerson')}
              onPress={() =>
                form.set(
                  'newOwners',
                  owners.filter((_, i) => i !== index),
                )
              }
            />
          ) : null}
        </View>
      ))}
      <Button
        testID="add-owner-slot"
        variant="outline"
        label={t('households.form.addAnotherOwner')}
        onPress={() => form.set('newOwners', [...owners, {}])}
      />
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
  const form = useSimpleForm(endSchema(), { date: '' });
  const { submit, failure, saving } = useSave(form, ['date'], async (v) => {
    await move.mutateAsync({ date: v.date, version: tenancy?.version ?? 0 });
    router.replace(`/flats/${flat.id}`);
  });
  if (!tenancy) {
    return (
      <AppScreen>
        <FormAlert>{t('households.noTenancy')}</FormAlert>
      </AppScreen>
    );
  }
  return (
    <Shell
      title={t('households.form.moveOutTitle', { label: flat.label })}
      flat={flat}
      onSubmit={() => void submit()}
      saving={saving}
      failure={failure}
      submitLabel={t('households.form.confirm')}
    >
      <DateField
        testID="move-out-date"
        label={t('households.form.moveOutDate')}
        value={form.values.date}
        onChange={(v) => form.set('date', v)}
        error={msg(t, form.errors.date)}
      />
      <AccessLossSummary flatId={flat.id} input={{ scope: 'TENANT_HOUSEHOLD' }} />
    </Shell>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  subtitle: { fontSize: 18, fontWeight: '600', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  preview: { backgroundColor: colors.soft, borderRadius: 8, padding: 12, fontSize: 14, color: colors.text },
  slot: { gap: 8, borderWidth: 1, borderColor: colors.border, borderRadius: 8, padding: 12 },
});
