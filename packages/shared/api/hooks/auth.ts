import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useRef, useState } from 'react';
import { useCountdown } from '../../auth/useCountdown';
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
export function useRequestCode(client: HspClient, session?: Pick<Session, 'getDeviceMark'>) {
  return useMutation({
    mutationFn: async (mobile: string) => requestCode(client, mobile, await session?.getDeviceMark()),
  });
}

/** Enters the code. On success the session is signed in and the profile is read again. */
export function useLogin(client: HspClient, session: Session, clientType: ClientType) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (input: { codeRequestId: string; mobile: string; code: string }) => {
      const tokens = await loginWithCode(client, { ...input, client: clientType }, await session.getDeviceMark());
      await session.signIn(tokens);
      queryClient.removeQueries({ queryKey: meQueryKey });
      return tokens;
    },
  });
}

/** Options of a logout. */
export interface EndOptions {
  /**
   * Runs first, best effort (its failure never stops the logout): the phone removes its push registration (F-010 N12) while its
   * session still works.
   */
  beforeEnd?: () => Promise<void>;
}

/**
 * Logs out: the API first, then this device. When the API cannot be reached the person stays signed in and the error is
 * shown, because the cookie can only be removed by the API (design 6.2). A 401 means the session is over anyway.
 */
function useEnd(client: HspClient, session: Session, call: (c: HspClient) => Promise<void>, options: EndOptions = {}) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      if (options.beforeEnd) {
        try {
          await options.beforeEnd();
        } catch {
          // best effort: the server removes the registration with the session anyway (F-010 AC-7.4)
        }
      }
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

export function useLogout(client: HspClient, session: Session, options?: EndOptions) {
  return useEnd(client, session, logout, options);
}

export function useLogoutAll(client: HspClient, session: Session, options?: EndOptions) {
  return useEnd(client, session, logoutAll, options);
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

export type LoginStep = { kind: 'mobile' } | { kind: 'code'; mobile: string; masked: string; validMinutes: number };

/**
 * The state of the login screens (S-1, S-2), the same for web and mobile: which step is shown, asking for a code, the
 * countdown for "Send again", and entering the code. The screens only draw it. `askForCode` and `submitCode` throw the
 * `ApiError` of the server, so each screen shows it next to the right field.
 *
 * The id of the code request (SEC-12) lives only here, in the memory of this screen: not in the address, not in storage.
 * "Send again" replaces it; a reload loses it on purpose, so the code screen is gone too.
 */
export function useLoginFlow(client: HspClient, session: Session, clientType: ClientType) {
  const [step, setStep] = useState<LoginStep>({ kind: 'mobile' });
  const countdown = useCountdown();
  const request = useRequestCode(client, session);
  const login = useLogin(client, session, clientType);
  const codeRequestId = useRef<string | null>(null);

  const askForCode = async (mobile: string) => {
    const answer = await request.mutateAsync(mobile);
    codeRequestId.current = answer.codeRequestId;
    countdown.start(answer.resendAfterSeconds);
    setStep({
      kind: 'code',
      mobile,
      masked: answer.maskedMobile,
      validMinutes: Math.ceil(answer.expiresInSeconds / 60),
    });
  };
  const submitCode = async (code: string) => {
    if (step.kind !== 'code' || !codeRequestId.current) throw new Error('No code was asked for yet');
    await login.mutateAsync({ codeRequestId: codeRequestId.current, mobile: step.mobile, code });
  };
  return {
    step,
    secondsLeft: countdown.remaining,
    askForCode,
    sendAgain: () => (step.kind === 'code' ? askForCode(step.mobile) : Promise.resolve()),
    submitCode,
    changeNumber: () => {
      codeRequestId.current = null;
      setStep({ kind: 'mobile' });
    },
  };
}
