'use client';

import { useMe } from '@hsp/shared/api';
import type { ReactNode } from 'react';
import { useEffect } from 'react';
import { usePathname, useRouter } from 'next/navigation';
import { useTranslation } from 'react-i18next';
import { useAuth, useHspClient, useSessionState } from '@/app/providers';
import { FormAlert } from '@/components/form/FormAlert';
import { Button } from '@/components/ui/button';
import { saveLanguage } from '@/lib/i18n';
import type { LanguageCode } from '@hsp/shared/constants';

export const WELCOME_PATH = '/welcome';

/** A neutral loading state: no flash of the login page while the session is being checked (design 6.2). */
export function PageLoading() {
  const { t } = useTranslation();
  return (
    <div className="flex min-h-screen items-center justify-center" role="status" aria-live="polite">
      <span className="text-muted-foreground">{t('session.starting')}</span>
    </div>
  );
}

/**
 * Every page except the login needs a session (AC-2.7). Without one the person goes to the login with the page they
 * wanted in `?next=` (AC-2.3). While the status is "invited" every page leads to the welcome step (AC-5.6). After login
 * the language of the profile wins (AC-7.3).
 */
export function RequireSession({ children }: { children: ReactNode }) {
  const { t, i18n } = useTranslation();
  const { ensureStarted, session } = useAuth();
  const state = useSessionState();
  const router = useRouter();
  const pathname = usePathname();
  const me = useMe(useHspClient(), state.status === 'signedIn');

  useEffect(() => ensureStarted(), [ensureStarted]);

  useEffect(() => {
    if (state.status !== 'signedOut') return;
    const next = `${pathname}${window.location.search}`;
    router.replace(
      state.reason === 'loggedOut' || pathname === '/' ? '/login' : `/login?next=${encodeURIComponent(next)}`,
    );
  }, [state, pathname, router]);

  const status = me.data?.status;
  useEffect(() => {
    if (status === 'INVITED' && pathname !== WELCOME_PATH) router.replace(WELCOME_PATH);
    else if (status && status !== 'INVITED' && pathname === WELCOME_PATH) router.replace('/');
  }, [status, pathname, router]);

  const language = me.data?.language;
  useEffect(() => {
    if (language && language !== i18n.language) {
      saveLanguage(language as LanguageCode);
      void i18n.changeLanguage(language);
    }
  }, [language, i18n]);

  if (state.status === 'unreachable' || (state.status === 'signedIn' && me.isError)) {
    return (
      <div className="mx-auto flex min-h-screen max-w-md flex-col justify-center gap-4 p-6">
        <FormAlert>{t('session.unreachable')}</FormAlert>
        <Button
          onClick={() => {
            if (state.status === 'unreachable') void session.start();
            else void me.refetch();
          }}
        >
          {t('common.tryAgain')}
        </Button>
      </div>
    );
  }
  if (state.status !== 'signedIn' || !me.data) return <PageLoading />;
  if ((status === 'INVITED') !== (pathname === WELCOME_PATH)) return <PageLoading />;
  return <>{children}</>;
}
