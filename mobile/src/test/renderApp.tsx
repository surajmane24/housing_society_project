import { createHspClient, renewWithToken, requestDefaults } from '@hsp/shared/api';
import { createSession } from '@hsp/shared/auth';
import { QueryClient } from '@tanstack/react-query';
import { render } from '@testing-library/react-native';
import type { ReactElement } from 'react';
import { Providers } from '@/providers';
import { memoryTokenStore } from './memoryTokenStore';

/** Renders a screen with a real session (mobile kind) on a fake server and an in-memory token store. */
export async function renderApp(
  ui: ReactElement,
  options: {
    fetch: typeof globalThis.fetch;
    refreshToken?: string | null;
    start?: boolean;
    /** Ask again after a failure, as the app does; without it a test sees the first answer. */
    retry?: boolean;
  },
) {
  const store = memoryTokenStore(options.refreshToken ?? null);
  const holder: { client?: ReturnType<typeof createHspClient> } = {};
  const session = createSession({
    client: 'MOBILE',
    refreshTokenStore: store,
    renewCall: (token) => renewWithToken(holder.client!, token),
    timers: { setTimeout: () => 0, clearTimeout: () => undefined },
  });
  const client = createHspClient({ baseUrl: 'http://api.test', fetch: options.fetch, session });
  holder.client = client;
  if (options.start) await session.start();
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { ...(options.retry ? requestDefaults.queries : { retry: false }), gcTime: 0 },
      mutations: { ...requestDefaults.mutations, gcTime: 0 },
    },
  });
  const view = await render(
    <Providers client={client} session={session} queryClient={queryClient}>
      {ui}
    </Providers>,
  );
  return { session, store, ...view };
}
