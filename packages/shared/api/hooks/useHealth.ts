import { useQuery } from '@tanstack/react-query';
import type { HspClient } from '../client';

export const healthQueryKey = ['health'] as const;

/**
 * Pattern for every query hook: take the client, call a typed endpoint, throw ApiError on failure
 * (the client already does), let TanStack Query handle retry and refetch.
 */
export function useHealth(client: HspClient) {
  return useQuery({
    queryKey: healthQueryKey,
    queryFn: async () => {
      const { data } = await client.GET('/actuator/health');
      if (!data) throw new Error('Empty health response');
      return data;
    },
    retry: 1,
    refetchInterval: 30_000,
  });
}
