import { ApiError, describeError, useLogout, useLogoutAll, useMe } from '@hsp/shared/api';
import { useRouter } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, StyleSheet, Text, View } from 'react-native';
import { Button } from '@/components/form/Button';
import { confirmAction } from '@/components/form/confirm';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { EmailConfirmSection } from '@/components/profile/EmailConfirmSection';
import { NotificationSettingsSection } from '@/components/notifications/NotificationSettingsSection';
import { TestMessageSection } from '@/components/notifications/TestMessageSection';
import { ProfileEditForm } from '@/components/profile/ProfileEditForm';
import { unregisterPush } from '@/lib/push';
import { useAuth, useHspClient } from '@/providers';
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

const LANGUAGE_NAMES: Record<string, string> = { en: 'English', hi: 'हिन्दी', mr: 'मराठी' };

/** S-8: view and edit the own data, log out, log out of all devices (AC-2.4, 2.5, 7.1, 7.2). */
export function ProfileScreen() {
  const { t } = useTranslation();
  const router = useRouter();
  const client = useHspClient();
  const { session } = useAuth();
  const me = useMe(client).data;
  // F-010 AC-7.4: the phone removes its push registration first (best effort; the server also removes it with the session)
  const beforeEnd = () => unregisterPush(client);
  const logout = useLogout(client, session, { beforeEnd });
  const logoutAll = useLogoutAll(client, session, { beforeEnd });
  const [editing, setEditing] = useState(false);
  if (!me) return null;

  const failure = logout.error ?? logoutAll.error;
  const busy = logout.isPending || logoutAll.isPending;
  // when the API cannot be reached the person stays signed in and is told so (design 6.2); on success the navigation
  // guard shows the login screen because the session has ended
  const askLogoutAll = () =>
    Alert.alert(
      t(`profile.${me.email ? 'logoutAllConfirmTitle' : 'logoutNoEmailTitle'}`),
      t(`profile.${me.email ? 'logoutAllConfirmText' : 'logoutNoEmailText'}`),
      [
        { text: t('common.cancel'), style: 'cancel' },
        { text: t('profile.logoutAll'), style: 'destructive', onPress: () => logoutAll.mutate() },
      ],
    );

  // F-025 AC-7.3: without an address there is no way back in, so the simple log-out asks too
  const askLogout = () =>
    me.email
      ? logout.mutate()
      : confirmAction({
          title: t('profile.logoutNoEmailTitle'),
          text: t('profile.logoutNoEmailText'),
          confirmLabel: t('profile.logout'),
          cancelLabel: t('common.cancel'),
          onConfirm: () => logout.mutate(),
        });

  return (
    <AppScreen>
      <Text style={styles.title}>{t('profile.title')}</Text>
      <View style={styles.card}>
        <Row label={t('profile.name')} value={me.name} testID="profile-name" />
        <Row label={t('profile.mobile')} value={me.mobile} testID="profile-mobile" />
        <Row label={t('profile.email')} value={me.email ?? t('profile.emailEmpty')} testID="profile-email" />
        {/* F-025 AC-8.1: it cannot be typed over here */}
        <Button
          testID="profile-change-email"
          variant="link"
          label={t('changeEmail.title')}
          onPress={() => router.push('/profile/email')}
        />
        <Row label={t('profile.language')} value={LANGUAGE_NAMES[me.language] ?? me.language} />
        <Row label={t('profile.society')} value={me.society.name} />
        {me.flatLabels.length > 0 ? <Row label={t('profile.flat')} value={me.flatLabels.join(', ')} /> : null}
        <Row label={t('profile.roles')} value={me.roles.map((r) => t(`roles.${r}`)).join(', ')} />
        <Row label={t('profile.status')} value={t(`member.status.${me.status}`)} />
      </View>
      <EmailConfirmSection key={me.email} me={me} />
      {editing ? (
        <ProfileEditForm me={me} onDone={() => setEditing(false)} />
      ) : (
        <Button testID="profile-edit" variant="outline" label={t('profile.edit')} onPress={() => setEditing(true)} />
      )}
      {failure && (
        <FormAlert>
          {failure instanceof ApiError && failure.isNetworkError
            ? t('profile.logoutFailed')
            : describeError(failure, t)}
        </FormAlert>
      )}
      <NotificationSettingsSection>
        <TestMessageSection />
      </NotificationSettingsSection>
      <Button
        testID="logout"
        variant="outline"
        label={logout.isPending ? t('profile.loggingOut') : t('profile.logout')}
        disabled={busy}
        onPress={askLogout}
      />
      <Button
        testID="logout-all"
        variant="outline"
        label={t('profile.logoutAll')}
        disabled={busy}
        onPress={askLogoutAll}
      />
      <Text style={styles.muted}>{t('profile.logoutAllHint')}</Text>
      <Button
        testID="open-status"
        variant="link"
        label={t('profile.systemStatus')}
        onPress={() => router.push('/status')}
      />
    </AppScreen>
  );
}

const styles = StyleSheet.create({
  title: { fontSize: 24, fontWeight: '600', color: colors.text },
  card: { borderWidth: 1, borderColor: colors.border, borderRadius: 12, padding: 16, gap: 12 },
  row: { gap: 2 },
  muted: { color: colors.muted, fontSize: 14 },
  value: { fontSize: 16, fontWeight: '500', color: colors.text },
});
