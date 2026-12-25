import { Stack, usePathname, useRouter } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { FormAlert } from '@/components/form/FormAlert';
import { Button } from '@/components/form/Button';
import { AppScreen } from '@/components/layout/AppScreen';
import { Loading } from '@/components/layout/Loading';
import { usePhotoCleanup } from '@/lib/photoCache';
import { useSharedFilesCleanup } from '@/lib/saveOrShareFile';
import { usePushTaps } from '@/lib/usePush';
import { wantedPage } from '@/navigation/wantedPage';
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
  // F-007 / B-041: no receipt, bill or expense file stays on the phone after a logout, nor from an earlier run of the app
  useSharedFilesCleanup(state.status);
  // F-009 AC-3.7: the same for the copies of photos the app made
  usePhotoCleanup(state.status);

  // The wanted page (AC-2.3): the page that was open when the session ended, or that was asked for at the start without
  // a session. A normal logout forgets it. It is opened after login by the (app) layout.
  const pathname = usePathname();
  const lastAppPath = useRef<string | null>(null);
  const before = useRef(state.status);
  useEffect(() => {
    if (state.status === 'signedIn') {
      lastAppPath.current = pathname;
    } else if (state.status === 'signedOut') {
      if (before.current === 'signedIn') {
        if (state.reason === 'expired') wantedPage.remember(lastAppPath.current);
        else wantedPage.forget();
      } else if (before.current === 'starting' && state.reason !== 'loggedOut' && !wantedPage.peek()) {
        wantedPage.remember(pathname);
      }
    }
    before.current = state.status;
  }, [state, pathname]);

  // F-010 AC-7.3: a tap on a push opens its Inbox item; logged out, the login comes first (the wanted page)
  const router = useRouter();
  usePushTaps({
    signedIn: () => state.status === 'signedIn',
    open: (path) => router.push(path as never),
    remember: (path) => wantedPage.remember(path),
  });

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
