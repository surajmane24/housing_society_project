// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it } from 'vitest';
import { createHspClient } from '../client';
import { useHealth } from './useHealth';

const wrapper = ({ children }: { children: ReactNode }) => (
  <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retryDelay: 1 } } })}>
    {children}
  </QueryClientProvider>
);

describe('useHealth', () => {
  it('returns the status through the generated client', async () => {
    const asked: string[] = [];
    const client = createHspClient({
      baseUrl: 'http://x',
      fetch: (async (request: Request) => {
        asked.push(`${request.method} ${request.url}`);
        return new Response('{"status":"UP"}', { headers: { 'content-type': 'application/json' } });
      }) as typeof fetch,
    });
    const { result } = renderHook(() => useHealth(client), { wrapper });
    await waitFor(() => expect(result.current.data?.status).toBe('UP'));
    // B-104: the address with a login; `/actuator` is closed behind the proxy
    expect(asked).toEqual(['GET http://x/api/v1/status']);
  });
  it.each([401, 404, 429, 500, 503])('reports an error for the answer %i (AC-B104.4)', async (status) => {
    const client = createHspClient({
      baseUrl: 'http://x',
      fetch: (async () => new Response('', { status })) as typeof fetch,
    });
    const { result } = renderHook(() => useHealth(client), { wrapper });
    await waitFor(() => expect(result.current.isError).toBe(true), { timeout: 3000 });
    expect(result.current.data).toBeUndefined();
  });
  it('reports an error when the API is not reachable', async () => {
    const client = createHspClient({
      baseUrl: 'http://x',
      fetch: (async () => {
        throw new TypeError('down');
      }) as typeof fetch,
    });
    const { result } = renderHook(() => useHealth(client), { wrapper });
    await waitFor(() => expect(result.current.isError).toBe(true), { timeout: 3000 });
  });
});
