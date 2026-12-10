import { createHspClient, type HspClient } from '@hsp/shared/api';
import { createI18n } from '@hsp/shared/i18n';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import Constants from 'expo-constants';
import { getLocales } from 'expo-localization';
import { createContext, useContext, useMemo, useState, type ReactNode } from 'react';
import { I18nextProvider } from 'react-i18next';
import { resolveApiBaseUrl } from '@/config/apiBaseUrl';
import { pickLanguage } from '@/lib/language';

const HspClientContext = createContext<HspClient | null>(null);

export function useHspClient(): HspClient {
  const client = useContext(HspClientContext);
  if (!client) throw new Error('useHspClient must be used inside <Providers>');
  return client;
}

export function Providers({
  children,
  client: injected,
  queryClient: injectedQueryClient,
}: {
  children: ReactNode;
  client?: HspClient;
  queryClient?: QueryClient;
}) {
  const [queryClient] = useState(() => injectedQueryClient ?? new QueryClient());
  const i18n = useMemo(() => createI18n(pickLanguage(getLocales().map((l) => l.languageCode))), []);
  const client = useMemo(
    () =>
      injected ??
      createHspClient({
        baseUrl: resolveApiBaseUrl({ hostUri: Constants.expoConfig?.hostUri }),
        getLanguage: () => i18n.language,
      }),
    [injected, i18n],
  );
  return (
    <QueryClientProvider client={queryClient}>
      <I18nextProvider i18n={i18n}>
        <HspClientContext.Provider value={client}>{children}</HspClientContext.Provider>
      </I18nextProvider>
    </QueryClientProvider>
  );
}
