import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useRef, useState } from 'react';
import { useCountdown } from '../../auth/useCountdown';
import type { HspClient } from '../client';
import { ApiError } from '../errors';
import {
  cancelEmailChange,
  enterNewEmail,
  fetchEmailChange,
  finishEmailChange,
  proveCurrentEmail,
  startEmailChange,
  type EmailChangeState,
} from '../loginEmail';
import { meQueryKey } from './auth';

export const emailChangeQueryKey = ['login-email-change'] as const;

/** Seconds until "Send again" can be pressed, so that nobody uses up his three codes of an hour while the first mail is on its way. */
const SEND_AGAIN_AFTER = 60;

/** The errors after which the server knows better than the screen where the change stands. */
const STATE_CHANGED = new Set([
  'EMAIL_CHANGE_NOT_PROVED',
  'CONCURRENT_MODIFICATION',
  'EMAIL_CODE_NOT_VALID',
  'EMAIL_SHARE_LIMIT',
  'EMAIL_COMMITTEE_SHARED',
]);

/**
 * S-62, the same for web and phone: my change of the login address. The step is kept by the server, so the screen opens at the right one again
 * after the person looked into the mail app; the typed address is kept by the screen only. `failure` is the last error, for `describeError`.
 */
export function useLoginEmailChange(client: HspClient) {
  const queryClient = useQueryClient();
  const query = useQuery({
    queryKey: emailChangeQueryKey,
    queryFn: () => fetchEmailChange(client),
    staleTime: 0,
    gcTime: 0,
    refetchOnMount: 'always',
  });
  const countdown = useCountdown();
  const [failure, setFailure] = useState<unknown>(null);
  const [changedTo, setChangedTo] = useState<string | null>(null);
  const running = useRef(false);
  const [busy, setBusy] = useState(false);

  const show = (state: EmailChangeState) => queryClient.setQueryData(emailChangeQueryKey, state);

  /** One call at a time; true when it succeeded. */
  const run = async (call: () => Promise<void>): Promise<boolean> => {
    if (running.current) return false;
    running.current = true;
    setBusy(true);
    setFailure(null);
    try {
      await call();
      return true;
    } catch (error) {
      setFailure(error);
      // B-121: without a place for its message the change is ended, too
      if (error instanceof ApiError && (STATE_CHANGED.has(error.code) || error.details.limit === 'account-mail')) {
        if (error.code === 'CONCURRENT_MODIFICATION') void queryClient.invalidateQueries({ queryKey: meQueryKey });
        await query.refetch();
      }
      return false;
    } finally {
      running.current = false;
      setBusy(false);
    }
  };

  return {
    state: query.data,
    loadError: query.data ? null : query.error,
    reload: () => void query.refetch(),
    busy,
    failure,
    /** Seconds until a code can be sent again. */
    secondsLeft: countdown.remaining,
    /** The new address after the change is done; then the screen shows what happened. */
    changedTo,
    start: () =>
      run(async () => {
        show(await startEmailChange(client));
        countdown.start(SEND_AGAIN_AFTER);
      }),
    proveCurrent: (code: string) =>
      run(async () => {
        show(await proveCurrentEmail(client, code));
        countdown.start(0);
      }),
    sendToNew: (email: string) =>
      run(async () => {
        show(await enterNewEmail(client, email));
        countdown.start(SEND_AGAIN_AFTER);
      }),
    finish: (email: string, code: string) =>
      run(async () => {
        const me = await finishEmailChange(client, { email, code });
        setChangedTo(me.email ?? email);
        queryClient.setQueryData(meQueryKey, me);
      }),
    cancel: () => run(() => cancelEmailChange(client)),
  };
}
