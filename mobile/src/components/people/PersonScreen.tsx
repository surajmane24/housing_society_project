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
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { CheckboxGroup } from '@/components/form/CheckboxGroup';
import { confirmAction } from '@/components/form/confirm';
import { FormAlert } from '@/components/form/FormAlert';
import { TextField } from '@/components/form/TextField';
import { AppScreen } from '@/components/layout/AppScreen';
import { ChangeEmailForm } from '@/components/people/ChangeEmailForm';
import { PersonStatusBadge } from '@/components/people/PersonStatusBadge';
import { useHspClient } from '@/providers';
import { colors } from '@/theme';

function Row({ label, value, testID }: { label: string; value: string; testID?: string }) {
  return (
    <View style={styles.row}>
      <Text style={styles.muted}>{label}</Text>
      <Text style={styles.value} testID={testID}>
        {value}
      </Text>
    </View>
  );
}

/** S-7: one person. Details for everyone who may see people; edit, number change and state changes for a Society Admin. */
export function PersonScreen({ id }: { id: string }) {
  const { t } = useTranslation();
  const client = useHspClient();
  const router = useRouter();
  const me = useMe(client).data;
  const person = usePerson(client, id);
  if (!me) return null;
  if (person.isPending) {
    return (
      <AppScreen>
        <Text style={styles.muted}>{t('common.loading')}</Text>
      </AppScreen>
    );
  }
  if (!person.data) {
    return (
      <AppScreen>
        <FormAlert>
          {person.error instanceof ApiError && person.error.status !== 404
            ? describeError(person.error, t)
            : t('people.details.loadFailed')}
        </FormAlert>
        <Button
          testID="person-retry"
          variant="outline"
          label={t('common.tryAgain')}
          onPress={() => void person.refetch()}
        />
        <Button
          testID="person-back"
          variant="link"
          label={t('people.details.back')}
          onPress={() => router.replace('/people')}
        />
      </AppScreen>
    );
  }
  return <PersonView person={person.data} permissions={me.permissions} />;
}

function PersonView({ person, permissions }: { person: PersonDetails; permissions: string[] }) {
  const { t } = useTranslation();
  const router = useRouter();
  const action = usePersonAction(useHspClient(), person.id);
  const [editing, setEditing] = useState(false);
  const [changingNumber, setChangingNumber] = useState(false);
  const [changingEmail, setChangingEmail] = useState(false);
  const canEdit = hasPermission(permissions, 'PEOPLE_EDIT');
  const canSetEmail = hasPermission(permissions, 'PEOPLE_LOGIN_EMAIL');
  const canDeactivate = hasPermission(permissions, 'PEOPLE_DEACTIVATE') && !person.self;
  const canInvite = hasPermission(permissions, 'PEOPLE_INVITE');
  const isInvite = person.status === 'INVITED' || person.status === 'INVITE_EXPIRED';
  const name = person.name;

  const run = (kind: PersonAction) => {
    action.mutateAsync({ action: kind, version: person.version }).then(
      () => {
        if (kind === 'cancel') router.replace('/people');
      },
      () => undefined, // shown from action.error
    );
  };
  const ask = (kind: PersonAction, key: string, testID: string) => (
    <Button
      testID={testID}
      variant="outline"
      label={t(`people.actions.${key}`)}
      onPress={() =>
        confirmAction({
          title: t(`people.actions.${kind}Title`, { name }),
          text: t(`people.actions.${kind}Text`),
          confirmLabel: t(`people.actions.${key}`),
          cancelLabel: t('common.cancel'),
          onConfirm: () => run(kind),
        })
      }
    />
  );

  return (
    <AppScreen>
      <Text style={styles.title} testID="person-name">
        {name}
      </Text>
      <PersonStatusBadge status={person.status} />
      {person.self ? <Text style={styles.muted}>{t('people.details.self')}</Text> : null}
      <View style={styles.card}>
        <Row label={t('people.columns.mobile')} value={person.mobile ?? person.maskedMobile} testID="person-mobile" />
        <Row
          label={t('loginEmail.label')}
          value={[person.email, t(`loginEmail.state.${person.emailState}`)].filter(Boolean).join('\n')}
          testID="person-email"
        />
        {/* F-025 AC-9.7: his own address only with a code from his old mailbox */}
        {canSetEmail && person.self ? (
          <>
            <Text style={styles.muted}>{t('personEmail.own')}</Text>
            <Button
              testID="person-own-email"
              variant="link"
              label={t('personEmail.ownLink')}
              onPress={() => router.push('/profile/email')}
            />
          </>
        ) : null}
        <Row label={t('people.columns.flat')} value={residenceText(person, t) || '—'} testID="person-flats" />
        <Row label={t('people.columns.roles')} value={person.roles.map((r) => t(`roles.${r}`)).join(', ')} />
        <Row
          label={t('people.columns.invited')}
          value={`${formatDate(person.invitedAt)}${person.invitedByName ? ` · ${t('people.invitedBy', { name: person.invitedByName })}` : ''}`}
        />
        {person.inviteValidUntil ? (
          <Row label={t('people.inviteValidUntil', { date: '' }).trim()} value={formatDate(person.inviteValidUntil)} />
        ) : null}
        <Row
          label={t('people.firstLogin')}
          value={person.firstLoginAt ? formatDateTime(person.firstLoginAt) : t('people.never')}
        />
        <Row
          label={t('people.lastLogin')}
          value={person.lastLoginAt ? formatDateTime(person.lastLoginAt) : t('people.never')}
        />
        {!person.mobile ? <Text style={styles.muted}>{t('people.fullNumberHidden')}</Text> : null}
      </View>
      {person.residences.length > 0 ? (
        <View style={styles.card} testID="person-residences">
          <Text style={styles.subtitle}>{t('people.residences')}</Text>
          {person.residences.map((r) => (
            <Text
              key={`${r.flatId}-${r.movedInOn ?? r.movedInBefore ?? ''}-${r.movedOutOn ?? ''}`}
              style={styles.muted}
            >
              {`${r.label} · ${t(`households.relation.${r.relation}`)} · ${formatMovedIn(r, t('households.before'))}${r.movedOutOn ? ` · ${t('people.residencesPast', { date: formatDateOnly(r.movedOutOn) })}` : ` · ${t('people.residencesCurrent')}`}`}
            </Text>
          ))}
        </View>
      ) : null}
      {action.error ? (
        <FormAlert>
          {action.error instanceof ApiError && action.error.code === 'CONCURRENT_MODIFICATION'
            ? `${t('people.stale')} ${t('people.reload')}`
            : describeError(action.error, t)}
        </FormAlert>
      ) : null}
      {canEdit && !editing ? (
        <Button testID="person-edit" variant="outline" label={t('common.edit')} onPress={() => setEditing(true)} />
      ) : null}
      {canEdit && !person.self && !changingNumber ? (
        <Button
          testID="person-change-mobile"
          variant="outline"
          label={t('people.actions.changeMobile')}
          onPress={() => setChangingNumber(true)}
        />
      ) : null}
      {canSetEmail && !person.self && !changingEmail ? (
        <Button
          testID="person-change-email"
          variant="outline"
          label={t('personEmail.change')}
          onPress={() => setChangingEmail(true)}
        />
      ) : null}
      {canDeactivate && person.status === 'ACTIVE' ? ask('deactivate', 'deactivate', 'person-deactivate') : null}
      {canDeactivate && person.status === 'DEACTIVATED' ? ask('reactivate', 'reactivate', 'person-reactivate') : null}
      {canInvite && isInvite ? (
        <>
          {ask('renew', 'renew', 'person-renew')}
          {ask('cancel', 'cancelInvite', 'person-cancel-invite')}
        </>
      ) : null}
      <Button
        testID="person-back"
        variant="link"
        label={t('people.details.back')}
        onPress={() => router.replace('/people')}
      />
      {editing ? <EditPersonForm person={person} onDone={() => setEditing(false)} /> : null}
      {changingEmail ? <ChangeEmailForm person={person} onDone={() => setChangingEmail(false)} /> : null}
      {changingNumber ? <ChangeMobileForm person={person} onDone={() => setChangingNumber(false)} /> : null}
    </AppScreen>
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
    defaultValues: { name: person.name, roles: person.roles.filter(isCommittee) as EditValues['roles'] },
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
    <View style={styles.card} testID="person-edit-form">
      <Text style={styles.subtitle}>{t('people.form.editTitle')}</Text>
      <Controller
        control={form.control}
        name="name"
        render={({ field }) => (
          <TextField
            testID="edit-name"
            label={t('people.form.name')}
            value={field.value}
            onChangeText={field.onChange}
            error={msg(errors.name?.message)}
          />
        )}
      />
      <Controller
        control={form.control}
        name="roles"
        render={({ field }) => (
          <CheckboxGroup
            testID="edit-roles"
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
      {failure ? <FormAlert>{failure}</FormAlert> : null}
      <Button
        testID="edit-save"
        label={form.formState.isSubmitting ? t('people.form.saving') : t('people.form.save')}
        disabled={form.formState.isSubmitting}
        onPress={() => void submit()}
      />
      <Button testID="edit-cancel" variant="outline" label={t('people.form.cancel')} onPress={onDone} />
    </View>
  );
}

function ChangeMobileForm({ person, onDone }: { person: PersonDetails; onDone: () => void }) {
  const { t } = useTranslation();
  const change = useChangeMobile(useHspClient(), person.id);
  const [failure, setFailure] = useState<string | null>(null);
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
    <View style={styles.card} testID="person-mobile-form">
      <Text style={styles.subtitle}>{t('people.actions.mobileTitle', { name: person.name })}</Text>
      <Controller
        control={form.control}
        name="mobile"
        render={({ field }) => (
          <TextField
            testID="new-mobile"
            label={t('people.form.mobile')}
            keyboardType="phone-pad"
            value={field.value}
            onChangeText={field.onChange}
            error={error ? t(error) : undefined}
          />
        )}
      />
      {failure ? <FormAlert>{failure}</FormAlert> : null}
      <Button
        testID="new-mobile-submit"
        label={t('people.actions.mobileConfirm')}
        onPress={() => {
          // validate first; the question is asked only for a valid number
          void form.trigger('mobile').then((valid) => {
            if (!valid) return;
            confirmAction({
              title: t('people.actions.mobileTitle', { name: person.name }),
              text: t('people.actions.mobileText'),
              confirmLabel: t('people.actions.mobileConfirm'),
              cancelLabel: t('common.cancel'),
              onConfirm: () => void form.handleSubmit((v) => send(v.mobile))(),
            });
          });
        }}
      />
      <Button testID="new-mobile-cancel" variant="outline" label={t('people.form.cancel')} onPress={onDone} />
    </View>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  subtitle: { fontSize: 18, fontWeight: '600', color: colors.text },
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 16, gap: 12 },
  row: { gap: 2 },
  muted: { color: colors.muted, fontSize: 14 },
  value: { fontSize: 16, fontWeight: '500', color: colors.text },
});
