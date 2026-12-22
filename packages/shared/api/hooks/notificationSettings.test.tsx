// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { createHspClient } from '../client';
import {
  myNotificationSettingsKey,
  societyNotificationSettingsKey,
  useMyNotificationSettings,
  useSaveSocietyNotificationSettings,
  useSocietyNotificationSettings,
  useUpdateMyNotificationSettings,
} from './notificationSettings';

const json = (body: unknown) =>
  new Response(JSON.stringify(body), { status: 200, headers: { 'content-type': 'application/json' } });
const channels = { email: 'SET_UP', push: 'SET_UP' };
const society = {
  autoDuesReminders: false,
  dueSoonDays: 3,
  overdueRepeatDays: 7,
  tenantsIncluded: true,
  residentBillPayment: true,
  channels,
};
const mine = { categories: [], email: { confirmed: false }, channels, devices: 0 };

function setup() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  );
  const fetch = vi.fn(async (r: Request) => {
    const path = new URL(r.url).pathname;
    if (path.endsWith('/me/notification-settings')) return json({ ...mine, devices: r.method === 'PUT' ? 2 : 0 });
    return json({ ...society, version: r.method === 'PUT' ? 1 : 0 });
  });
  const client = createHspClient({ baseUrl: 'http://x', fetch: fetch as unknown as typeof globalThis.fetch });
  const calls = () => fetch.mock.calls.map(([r]) => `${r.method} ${new URL(r.url).pathname}`);
  return { client, wrapper, queryClient, calls };
}

describe('notification settings hooks (F-010 N6, N7, N13, N14)', () => {
  it('reads the society settings and puts the saved answer into the cache', async () => {
    const s = setup();
    const read = renderHook(() => useSocietyNotificationSettings(s.client), { wrapper: s.wrapper });
    await waitFor(() => expect(read.result.current.data?.version).toBe(0));
    const save = renderHook(() => useSaveSocietyNotificationSettings(s.client), { wrapper: s.wrapper });
    await act(async () => {
      await save.result.current.mutateAsync({ ...society, version: 0 } as never);
    });
    expect(s.queryClient.getQueryData<{ version: number }>(societyNotificationSettingsKey)?.version).toBe(1);
    expect(s.calls()).toEqual(['GET /api/v1/notification-settings', 'PUT /api/v1/notification-settings']);
  });

  it('reads my settings and keeps the answer of a change', async () => {
    const s = setup();
    const read = renderHook(() => useMyNotificationSettings(s.client), { wrapper: s.wrapper });
    await waitFor(() => expect(read.result.current.data?.devices).toBe(0));
    const update = renderHook(() => useUpdateMyNotificationSettings(s.client), { wrapper: s.wrapper });
    await act(async () => {
      await update.result.current.mutateAsync({ preferences: [{ category: 'X', channel: 'PUSH', enabled: false }] });
    });
    expect(s.queryClient.getQueryData<{ devices: number }>(myNotificationSettingsKey)?.devices).toBe(2);
    expect(s.calls()).toEqual(['GET /api/v1/me/notification-settings', 'PUT /api/v1/me/notification-settings']);
  });
});
