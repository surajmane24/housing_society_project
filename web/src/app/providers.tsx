'use client';

import { createHspClient, type HspClient } from '@hsp/shared/api';
import { createI18n } from '@hsp/shared/i18n';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { createContext, useContext, useMemo, useState, type ReactNode } from 'react';
import { I18nextProvider } from 'react-i18next';
import { detectLanguage } from '@/lib/i18n';

const HspClientContext = createContext<HspClient | null>(null);

export function useHspClient(): HspClient {
  const client = useContext(HspClientContext);
  if (!client) throw new Error('useHspClient must be used inside <Providers>');
  return client;
}

export function Providers({ children, client: injected }: { children: ReactNode; client?: HspClient }) {
  const [queryClient] = useState(() => new QueryClient());
  // Start in English on the server and on the first client render (no hydration mismatch); the language switch is applied in StarterStatus.
  const i18n = useMemo(() => createI18n('en'), []);
  const client = useMemo(
    () =>
      injected ??
      createHspClient({
        baseUrl: process.env.NEXT_PUBLIC_API_BASE_URL ?? 'http://localhost:8080',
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

export { detectLanguage };
