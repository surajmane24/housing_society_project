import { useMe } from '@hsp/shared/api';
import { Stack, useRouter } from 'expo-router';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { Loading } from '@/components/layout/Loading';
import { usePushRegistration } from '@/lib/usePush';
import { wantedPage } from '@/navigation/wantedPage';
import { useHspClient } from '@/providers';

/**
 * Screens after login. While the status is "invited" only the welcome step exists (AC-5.6); afterwards the other
 * screens. After login the language of the profile wins (AC-7.3).
 */
export default function AppLayout() {
  const { t, i18n } = useTranslation();
  const me = useMe(useHspClient());
  const language = me.data?.language;
  useEffect(() => {
    if (language && language !== i18n.language) void i18n.changeLanguage(language);
  }, [language, i18n]);

  // F-010 AC-7.1: the phone registers for push after login (and after the welcome step), asking for the permission first
  const client = useHspClient();
  usePushRegistration(client, me.data);

  // After login, and after the welcome step if there is one, the wanted page opens (AC-2.3)
  const router = useRouter();
  const ready = me.data !== undefined && me.data.status !== 'INVITED';
  useEffect(() => {
    if (!ready) return;
    const page = wantedPage.take();
    if (page) router.replace(page as never);
  }, [ready, router]);

  if (me.isError) {
    return (
      <AppScreen center>
        <FormAlert>{t('session.unreachable')}</FormAlert>
        <Button label={t('common.tryAgain')} onPress={() => void me.refetch()} />
      </AppScreen>
    );
  }
  if (!me.data) return <Loading />;
  const invited = me.data.status === 'INVITED';
  return (
    <Stack screenOptions={{ headerShown: false }}>
      <Stack.Protected guard={invited}>
        <Stack.Screen name="welcome" />
      </Stack.Protected>
      <Stack.Protected guard={!invited}>
        <Stack.Screen name="index" />
        <Stack.Screen name="dashboard" />
        <Stack.Screen name="profile" />
        <Stack.Screen name="profile/email" />
        <Stack.Screen name="status" />
        <Stack.Screen name="people/index" />
        <Stack.Screen name="people/invite" />
        <Stack.Screen name="people/[id]" />
        <Stack.Screen name="society" />
        <Stack.Screen name="wings" />
        <Stack.Screen name="flats/index" />
        <Stack.Screen name="flats/new" />
        <Stack.Screen name="flats/[id]/index" />
        <Stack.Screen name="flats/[id]/edit" />
        <Stack.Screen name="flats/link-residents" />
        <Stack.Screen name="flats/[id]/owners/new" />
        <Stack.Screen name="flats/[id]/tenancy/new" />
        <Stack.Screen name="flats/[id]/tenancy/tenants/new" />
        <Stack.Screen name="flats/[id]/family/new" />
        <Stack.Screen name="flats/[id]/transfer" />
        <Stack.Screen name="flats/[id]/move-out" />
        <Stack.Screen name="my-flat" />
        <Stack.Screen name="bills/index" />
        <Stack.Screen name="bills/[id]" />
        <Stack.Screen name="notices/index" />
        <Stack.Screen name="notices/all" />
        <Stack.Screen name="notices/[id]" />
        <Stack.Screen name="my-complaints/index" />
        <Stack.Screen name="my-complaints/new" />
        <Stack.Screen name="complaints/index" />
        <Stack.Screen name="complaints/[id]" />
        <Stack.Screen name="expenses/index" />
        <Stack.Screen name="expenses/[id]" />
        <Stack.Screen name="dues/index" />
        <Stack.Screen name="dues/[flatId]/index" />
        <Stack.Screen name="dues/[flatId]/pay" />
        <Stack.Screen name="payments/index" />
        <Stack.Screen name="payments/[id]" />
        <Stack.Screen name="my-bills/index" />
        <Stack.Screen name="my-bills/[id]" />
        <Stack.Screen name="my-dues/index" />
        <Stack.Screen name="my-payments/index" />
        <Stack.Screen name="my-payments/[id]" />
      </Stack.Protected>
    </Stack>
  );
}
