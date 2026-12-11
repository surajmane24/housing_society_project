'use client';

import { ApiError, createHspClient, renewWithToken, type HspClient } from '@hsp/shared/api';
import type { Session, SessionState } from '@hsp/shared/auth';
import { createI18n } from '@hsp/shared/i18n';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  useSyncExternalStore,
  type ReactNode,
} from 'react';
import { I18nextProvider } from 'react-i18next';
import { detectLanguage } from '@/lib/i18n';
import { AUTH_CHANNEL, createWebSession } from '@/lib/webSession';

const HspClientContext = createContext<HspClient | null>(null);

interface AuthContextValue {
  session: Session;
  /** Renews once with the cookie, the first time a screen that needs to know the login state is shown. */
  ensureStarted: () => void;
}
const AuthContext = createContext<AuthContextValue | null>(null);

export function useHspClient(): HspClient {
  const client = useContext(HspClientContext);
  if (!client) throw new Error('useHspClient must be used inside <Providers>');
  return client;
}

export function useAuth(): AuthContextValue {
  const auth = useContext(AuthContext);
  if (!auth) throw new Error('useAuth must be used inside <Providers>');
  return auth;
}

const STARTING: SessionState = { status: 'starting' };

/** The login state of this page, updated when it changes. */
export function useSessionState(): SessionState {
  const { session } = useAuth();
  return useSyncExternalStore(session.subscribe, session.getState, () => STARTING);
}

/** Tells the other tabs that this person logged out (design 6.2). */
export function broadcastLogout(): void {
  if (typeof BroadcastChannel === 'undefined') return;
  const channel = new BroadcastChannel(AUTH_CHANNEL);
  channel.postMessage({ type: 'logout' });
  channel.close();
}

export function Providers({
  children,
  client: injected,
  session: injectedSession,
}: {
  children: ReactNode;
  /** For tests. */
  client?: HspClient;
  /** For tests. */
  session?: Session;
}) {
  const [queryClient] = useState(
    () =>
      new QueryClient({
        defaultOptions: {
          queries: {
            // an answer of the server (4xx) will not change by asking again; a broken connection may
            retry: (count, error) =>
              !(error instanceof ApiError && error.status >= 400 && error.status < 500) && count < 2,
            retryDelay: (attempt) => Math.min(500 * 2 ** attempt, 4000),
          },
        },
      }),
  );
  // Start in English on the server and on the first client render (no hydration mismatch); the language switch follows after.
  const i18n = useMemo(() => createI18n('en'), []);
  const built = useMemo(() => {
    let client: HspClient | undefined = injected;
    const session =
      injectedSession ??
      createWebSession({
        renewCall: () => renewWithToken(client as HspClient),
        // somebody else logged in in another tab: this page must not go on showing the first person
        onPersonChanged: () => window.location.reload(),
      });
    client ??= createHspClient({
      baseUrl: process.env.NEXT_PUBLIC_API_BASE_URL ?? 'http://localhost:8080',
      getLanguage: () => i18n.language,
      session,
      credentialsForAuthPaths: true,
    });
    return { client, session };
  }, [injected, injectedSession, i18n]);

  const started = useRef(false);
  const ensureStarted = useCallback(() => {
    if (started.current) return;
    started.current = true;
    void built.session.start();
  }, [built.session]);
  const auth = useMemo(() => ({ session: built.session, ensureStarted }), [built.session, ensureStarted]);

  useEffect(() => {
    // another tab logged out: leave this one, too
    const channel = typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel(AUTH_CHANNEL);
    if (channel) {
      channel.onmessage = (event: MessageEvent) => {
        if (event.data?.type !== 'logout') return;
        queryClient.clear();
        void built.session.signOut('loggedOut').then(() => window.location.replace('/login'));
      };
    }
    // the Back button may bring a page back from the browser's memory: load it again, so no old data is shown (AC-2.4)
    const onPageShow = (event: PageTransitionEvent) => {
      if (event.persisted) window.location.reload();
    };
    window.addEventListener('pageshow', onPageShow);
    return () => {
      channel?.close();
      window.removeEventListener('pageshow', onPageShow);
    };
  }, [built.session, queryClient]);

  return (
    <QueryClientProvider client={queryClient}>
      <I18nextProvider i18n={i18n}>
        <HspClientContext.Provider value={built.client}>
          <AuthContext.Provider value={auth}>{children}</AuthContext.Provider>
        </HspClientContext.Provider>
      </I18nextProvider>
    </QueryClientProvider>
  );
}

export { detectLanguage };
