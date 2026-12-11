import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { FormAlert } from '@/components/form/FormAlert';
import { Button } from '@/components/form/Button';
import { AppScreen } from '@/components/layout/AppScreen';
import { Loading } from '@/components/layout/Loading';
import { Providers, useAuth, useSessionState } from '@/providers';

export default function RootLayout() {
  return (
    <Providers>
      <StatusBar style="auto" />
      <Navigation />
    </Providers>
  );
}

/**
 * Who may open what (AC-2.7): without a session only the login screen exists; with one, the app screens. The guards
 * make the navigator itself switch when the login state changes, so no screen of the app can be reached before login.
 */
function Navigation() {
  const { t } = useTranslation();
  const { session, ensureStarted } = useAuth();
  const state = useSessionState();
  useEffect(() => ensureStarted(), [ensureStarted]);

  if (state.status === 'starting') return <Loading />;
  if (state.status === 'unreachable') {
    return (
      <AppScreen center>
        <FormAlert>{t('session.unreachable')}</FormAlert>
        <Button label={t('common.tryAgain')} onPress={() => void session.start()} />
      </AppScreen>
    );
  }
  const signedIn = state.status === 'signedIn';
  return (
    <Stack screenOptions={{ headerShown: false }}>
      <Stack.Protected guard={signedIn}>
        <Stack.Screen name="(app)" />
      </Stack.Protected>
      <Stack.Protected guard={!signedIn}>
        <Stack.Screen name="(auth)" />
      </Stack.Protected>
    </Stack>
  );
}
