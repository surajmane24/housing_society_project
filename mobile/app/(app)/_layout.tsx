import { useMe } from '@hsp/shared/api';
import { Stack } from 'expo-router';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { Button } from '@/components/form/Button';
import { FormAlert } from '@/components/form/FormAlert';
import { AppScreen } from '@/components/layout/AppScreen';
import { Loading } from '@/components/layout/Loading';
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
        <Stack.Screen name="profile" />
        <Stack.Screen name="status" />
        <Stack.Screen name="people/index" />
      </Stack.Protected>
    </Stack>
  );
}
