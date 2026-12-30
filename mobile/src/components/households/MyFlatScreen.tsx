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
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Share, StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { ChoiceField } from '@/components/form/ChoiceField';
import { EmailAddressField } from '@/components/form/EmailAddressField';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { DateField } from '@/components/households/DateField';
import { useSimpleForm } from '@/components/households/useSimpleForm';
import { PersonStatusBadge } from '@/components/people/PersonStatusBadge';
import { AppScreen } from '@/components/layout/AppScreen';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

/** S-18 on the phone (US-9): one card per current flat with my household; the head (owner or tenant) manages the family. */
export function MyFlatScreen() {
  const { t } = useTranslation();
  const flats = useMyFlats(useHspClient());
  if (flats.isPending) {
    return (
      <AppScreen>
        <Text style={styles.muted}>{t('common.loading')}</Text>
      </AppScreen>
    );
  }
  if (!flats.data) {
    return (
      <AppScreen>
        <FormAlert>{flats.error ? describeError(flats.error, t) : t('myFlat.loadFailed')}</FormAlert>
        <Button
          testID="my-flat-retry"
          variant="outline"
          label={t('common.tryAgain')}
          onPress={() => void flats.refetch()}
        />
      </AppScreen>
    );
  }
  return (
    <AppScreen>
      <Text style={styles.title} accessibilityRole="header">
        {t('myFlat.title')}
      </Text>
      {flats.data.length === 0 ? <Text style={styles.muted}>{t('myFlat.empty')}</Text> : null}
      {flats.data.map((f) => (
        <FlatCard key={f.flatId} flat={f} />
      ))}
    </AppScreen>
  );
}

function FlatCard({ flat }: { flat: MyFlat }) {
  const { t } = useTranslation();
  const [adding, setAdding] = useState(false);
  const [removing, setRemoving] = useState<MyFlat['household'][number] | null>(null);
  const [invitedName, setInvitedName] = useState<string | null>(null);
  return (
    <View style={styles.card} testID={`my-flat-${flat.label}`}>
      <Text style={styles.subtitle}>{t('myFlat.flatTitle', { label: flat.label })}</Text>
      <Text style={styles.muted}>
        {t('myFlat.wing', { name: flat.wingName })} ·{' '}
        {t('myFlat.details', {
          type: t(`structure.flatType.${flat.type}`),
          floor: flat.floor,
          area: formatArea(flat.area),
        })}
      </Text>
      <Text>{t('myFlat.yourRelation', { relation: t(`households.relation.${flat.myRelation}`).toLowerCase() })}</Text>
      <Text style={styles.heading}>{t('myFlat.household')}</Text>
      {flat.household.map((m) => (
        <View key={m.linkId} style={styles.member} testID={`my-member-${m.linkId}`}>
          <Text style={styles.name}>
            {m.name}
            {m.primary ? ` · ${t('households.primary')}` : ''}
          </Text>
          <Text>
            {m.relation === 'FAMILY' && m.familyRelation
              ? t(`households.familyRelation.${m.familyRelation}`)
              : t(`households.relation.${m.relation}`)}
          </Text>
          <Text style={styles.muted}>{m.mobile ?? m.maskedMobile}</Text>
          <Text style={styles.muted}>{formatMovedIn(m, t('households.before'))}</Text>
          <PersonStatusBadge status={m.memberStatus as PersonStatus} />
          {flat.head && m.relation === 'FAMILY' ? (
            <Button
              testID={`remove-${m.linkId}`}
              variant="outline"
              label={`${t('myFlat.remove')} ${m.name}`}
              onPress={() => setRemoving(m)}
            />
          ) : null}
        </View>
      ))}
      {flat.head && flat.household.every((m) => m.relation !== 'FAMILY') ? (
        <Text style={styles.muted}>{t('myFlat.noFamily')}</Text>
      ) : null}
      {(flat.primaryOwnerName && flat.myHousehold !== 'OWNER') ||
      (flat.primaryTenantName && flat.myHousehold !== 'TENANT') ? (
        <View testID="other-household">
          <Text style={styles.heading}>{t('myFlat.otherHousehold')}</Text>
          {flat.primaryOwnerName && flat.myHousehold !== 'OWNER' ? (
            <Text>
              {t('myFlat.primaryOwner', { name: flat.primaryOwnerName, mobile: flat.primaryOwnerMaskedMobile ?? '' })}
            </Text>
          ) : null}
          {flat.primaryTenantName && flat.myHousehold !== 'TENANT' ? (
            <Text>
              {t('myFlat.primaryTenant', {
                name: flat.primaryTenantName,
                mobile: flat.primaryTenantMaskedMobile ?? '',
              })}
            </Text>
          ) : null}
        </View>
      ) : null}
      {flat.head && !adding && !invitedName ? (
        <Button testID="add-family" label={t('myFlat.addFamily')} onPress={() => setAdding(true)} />
      ) : null}
      {adding ? (
        <AddFamilyForm
          flat={flat}
          onDone={(name) => {
            setAdding(false);
            setInvitedName(name);
          }}
          onCancel={() => setAdding(false)}
        />
      ) : null}
      {invitedName ? <InvitedNote name={invitedName} onClose={() => setInvitedName(null)} /> : null}
      {removing ? <RemoveFamilyForm flat={flat} member={removing} onDone={() => setRemoving(null)} /> : null}
    </View>
  );
}

function InvitedNote({ name, onClose }: { name: string; onClose: () => void }) {
  const { t } = useTranslation();
  const me = useMe(useHspClient()).data;
  const [shared, setShared] = useState(false);
  if (!me) return null;
  const text = buildInviteText(t, { societyName: me.society.name, webAppUrl: me.webAppUrl });
  return (
    <View style={styles.box} testID="my-flat-invited">
      <Text>{t('myFlat.added', { name })}</Text>
      <Text style={styles.preview} testID="invite-text">
        {text}
      </Text>
      {shared ? <FormAlert tone="info">{t('people.invited.copied')}</FormAlert> : null}
      <Button
        testID="invite-share"
        label={t('people.invited.copy')}
        onPress={() => void Share.share({ message: text }).then((r) => setShared(r.action === Share.sharedAction))}
      />
      <Button testID="invite-done" variant="outline" label={t('households.invited.done')} onPress={onClose} />
    </View>
  );
}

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
  const form = useSimpleForm(myFamilySchema(), { name: '', mobile: '', email: '', familyRelation: '', movedInOn: '' });
  const e = form.errors;
  const msg = (m?: string) => (m ? t(m) : undefined);
  const submit = async () => {
    const v = form.validate();
    if (!v) return;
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
      const shown = ['name', 'mobile', 'email', 'familyRelation', 'movedInOn'].filter((f) => found[f]);
      if (shown.length > 0) form.fail(Object.fromEntries(shown.map((f) => [f, found[f] as string])));
      else
        setFailure(
          error instanceof ApiError && error.code === 'MOBILE_NOT_AVAILABLE'
            ? t('myFlat.numberNotAvailable')
            : describeError(error, t),
        );
    }
  };
  return (
    <View style={styles.box} testID="add-family-form">
      <Text style={styles.heading}>{t('myFlat.addTitle', { label: flat.label })}</Text>
      <TextField
        testID="fam-name"
        label={t('myFlat.name')}
        value={form.values.name}
        onChangeText={(v) => form.set('name', v)}
        error={msg(e.name)}
      />
      <TextField
        testID="fam-mobile"
        label={t('myFlat.mobile')}
        keyboardType="phone-pad"
        value={form.values.mobile}
        onChangeText={(v) => form.set('mobile', v)}
        error={msg(e.mobile)}
      />
      <EmailAddressField
        testID="fam-email"
        audience="resident"
        value={form.values.email}
        onChangeText={(v) => form.set('email', v)}
        error={msg(e.email)}
      />
      <ChoiceField
        testID="fam-relation"
        label={t('myFlat.relation')}
        options={FAMILY_RELATIONS.map((r) => ({ value: r, label: t(`households.familyRelation.${r}`) }))}
        value={form.values.familyRelation}
        onChange={(v) => form.set('familyRelation', v)}
        error={msg(e.familyRelation)}
        changeLabel={t('households.picker.change')}
        chooseLabel={t('households.form.chooseRelation')}
      />
      <DateField
        testID="fam-in"
        label={t('myFlat.movedInOn')}
        value={form.values.movedInOn}
        onChange={(v) => form.set('movedInOn', v)}
        error={msg(e.movedInOn)}
      />
      {failure ? <FormAlert>{failure}</FormAlert> : null}
      <Button testID="fam-save" label={t('myFlat.save')} onPress={() => void submit()} />
      <Button testID="fam-cancel" variant="outline" label={t('myFlat.cancel')} onPress={onCancel} />
    </View>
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
  const form = useSimpleForm(endSchema(), { date: '' });
  const submit = async () => {
    const v = form.validate();
    if (!v) return;
    setFailure(null);
    try {
      await end.mutateAsync({ linkId: member.linkId, date: v.date, version: member.version });
      onDone();
    } catch (error) {
      setFailure(describeError(error, t));
    }
  };
  return (
    <View style={styles.box} testID="remove-family-form">
      <Text style={styles.heading}>{t('myFlat.removeTitle', { name: member.name })}</Text>
      <Text style={styles.muted}>{t('myFlat.removeText')}</Text>
      <DateField
        testID="rm-date"
        label={t('myFlat.removeDate')}
        value={form.values.date}
        onChange={(v) => form.set('date', v)}
        error={form.errors.date ? t(form.errors.date) : undefined}
      />
      {failure ? <FormAlert>{failure}</FormAlert> : null}
      <Button testID="rm-confirm" label={t('myFlat.removeConfirm')} onPress={() => void submit()} />
      <Button testID="rm-cancel" variant="outline" label={t('myFlat.cancel')} onPress={onDone} />
    </View>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  subtitle: { fontSize: 20, fontWeight: '600', color: colors.text },
  heading: { fontSize: 16, fontWeight: '600', color: colors.text, marginTop: 8 },
  name: { fontSize: 16, fontWeight: '500', color: colors.text },
  muted: { color: colors.muted, fontSize: 14 },
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 12, gap: 6 },
  member: { gap: 2, paddingVertical: 6, borderTopWidth: 1, borderTopColor: colors.border },
  box: { borderWidth: 1, borderColor: colors.border, borderRadius: 8, padding: 12, gap: 8 },
  preview: { backgroundColor: colors.soft, borderRadius: 8, padding: 12, fontSize: 14, color: colors.text },
});
