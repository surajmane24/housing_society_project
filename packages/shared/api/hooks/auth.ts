import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { Session } from '../../auth/session';
import {
  activate,
  fetchMe,
  loginWithCode,
  logout,
  logoutAll,
  requestCode,
  type ActivationInput,
  type ClientType,
} from '../auth';
import { ApiError } from '../errors';
import type { HspClient } from '../client';

export const meQueryKey = ['me'] as const;

/** Asks for a login code. The answer is the same for every valid number (BR-7). */
export function useRequestCode(client: HspClient) {
  return useMutation({ mutationFn: (mobile: string) => requestCode(client, mobile) });
}

/** Enters the code. On success the session is signed in and the profile is read again. */
export function useLogin(client: HspClient, session: Session, clientType: ClientType) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (input: { mobile: string; code: string }) => {
      const tokens = await loginWithCode(client, { ...input, client: clientType });
      await session.signIn(tokens);
      queryClient.removeQueries({ queryKey: meQueryKey });
      return tokens;
    },
  });
}

/**
 * Logs out: the API first, then this device. When the API cannot be reached the person stays signed in and the error is
 * shown, because the cookie can only be removed by the API (design 6.2). A 401 means the session is over anyway.
 */
function useEnd(client: HspClient, session: Session, call: (c: HspClient) => Promise<void>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      try {
        await call(client);
      } catch (error) {
        if (!(error instanceof ApiError && error.status === 401)) throw error;
      }
      queryClient.clear();
      await session.signOut('loggedOut');
    },
  });
}

export function useLogout(client: HspClient, session: Session) {
  return useEnd(client, session, logout);
}

export function useLogoutAll(client: HspClient, session: Session) {
  return useEnd(client, session, logoutAll);
}

export function useMe(client: HspClient, enabled = true) {
  return useQuery({ queryKey: meQueryKey, queryFn: () => fetchMe(client), enabled, staleTime: 60_000 });
}

/** The welcome step (AC-5.6). */
export function useActivate(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: ActivationInput) => activate(client, input),
    onSuccess: (me) => queryClient.setQueryData(meQueryKey, me),
  });
}
