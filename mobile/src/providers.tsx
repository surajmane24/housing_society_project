import { ApiError, createHspClient, renewWithToken, type HspClient } from '@hsp/shared/api';
import { createSession, type RefreshTokenStore, type Session, type SessionState } from '@hsp/shared/auth';
import { createI18n } from '@hsp/shared/i18n';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import Constants from 'expo-constants';
import { getLocales } from 'expo-localization';
import {
  createContext,
  useCallback,
  useContext,
  useMemo,
  useRef,
  useState,
  useSyncExternalStore,
  type ReactNode,
} from 'react';
import { I18nextProvider } from 'react-i18next';
import { resolveApiBaseUrl } from '@/config/apiBaseUrl';
import { pickLanguage } from '@/lib/language';
import { createSecureTokenStore, deviceMarkStore } from '@/lib/secureTokenStore';

const HspClientContext = createContext<HspClient | null>(null);

interface AuthContextValue {
  session: Session;
  /** Renews once with the stored token, the first time a screen needs to know the login state. */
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

/** The login state of the app, updated when it changes. */
export function useSessionState(): SessionState {
  const { session } = useAuth();
  return useSyncExternalStore(session.subscribe, session.getState, () => STARTING);
}

export function Providers({
  children,
  client: injected,
  queryClient: injectedQueryClient,
  session: injectedSession,
  tokenStore: injectedTokenStore,
}: {
  children: ReactNode;
  /** For tests. */
  client?: HspClient;
  queryClient?: QueryClient;
  /** For tests. */
  session?: Session;
  /** For tests: where the renewal token is kept. The app uses the phone's protected storage. */
  tokenStore?: RefreshTokenStore;
}) {
  const [queryClient] = useState(
    () =>
      injectedQueryClient ??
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
  const i18n = useMemo(() => createI18n(pickLanguage(getLocales().map((l) => l.languageCode))), []);
  const built = useMemo(() => {
    let client: HspClient | undefined = injected;
    const session =
      injectedSession ??
      createSession({
        client: 'MOBILE',
        refreshTokenStore: injectedTokenStore ?? createSecureTokenStore(),
        deviceMarkStore,
        renewCall: (refreshToken) => renewWithToken(client as HspClient, refreshToken),
      });
    client ??= createHspClient({
      baseUrl: resolveApiBaseUrl({ hostUri: Constants.expoConfig?.hostUri }),
      getLanguage: () => i18n.language,
      session,
    });
    return { client, session };
  }, [injected, injectedSession, injectedTokenStore, i18n]);

  const started = useRef(false);
  const ensureStarted = useCallback(() => {
    if (started.current) return;
    started.current = true;
    void built.session.start();
  }, [built.session]);
  const auth = useMemo(() => ({ session: built.session, ensureStarted }), [built.session, ensureStarted]);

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
