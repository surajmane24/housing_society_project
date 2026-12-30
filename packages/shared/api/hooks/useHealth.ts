import { useQuery } from '@tanstack/react-query';
import type { HspClient } from '../client';

export const healthQueryKey = ['health'] as const;

/**
 * "System status" on web and phone (B-104). The address needs the login; the ones for the operator (`/actuator`) stay closed behind the proxy.
 * Pattern for every query hook: take the client, call a typed endpoint, throw ApiError on failure
 * (the client already does), let TanStack Query handle retry and refetch.
 */
export function useHealth(client: HspClient) {
  return useQuery({
    queryKey: healthQueryKey,
    queryFn: async () => {
      const { data } = await client.GET('/api/v1/status');
      if (!data) throw new Error('Empty health response');
      return data;
    },
    retry: 1,
    refetchInterval: 30_000,
  });
}
