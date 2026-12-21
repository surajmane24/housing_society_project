import type { HspClient } from '@hsp/shared/api';
import { useEffect, useRef } from 'react';
import { registerForPush, watchPushTaps, watchPushToken, type PushLanguage, type PushOpen } from '@/lib/push';

/** The parts of the profile that decide the push registration. */
export interface PushProfile {
  status: string;
  language: string;
  permissions: string[];
}

function asLanguage(language: string): PushLanguage {
  return language === 'hi' || language === 'mr' ? language : 'en';
}

/**
 * AC-7.1: once the person is logged in and past the welcome step (and may have an inbox), the phone registers for push, and again
 * when the token or the language changes. An invited person (no `NOTIFICATIONS_OWN`) registers nothing.
 */
export function usePushRegistration(client: HspClient, me: PushProfile | undefined): void {
  const allowed = me !== undefined && me.status !== 'INVITED' && me.permissions.includes('NOTIFICATIONS_OWN');
  const language = asLanguage(me?.language ?? 'en');
  const current = useRef(language);
  current.current = language;
  useEffect(() => {
    if (!allowed) return undefined;
    void registerForPush(client, language);
    return watchPushToken(client, () => current.current);
  }, [allowed, client, language]);
}

/** AC-7.3: taps on pushes open the Inbox item, after the login when logged out. Mounted once, at the root of the app. */
export function usePushTaps(target: PushOpen): void {
  const latest = useRef(target);
  latest.current = target;
  useEffect(
    () =>
      watchPushTaps({
        signedIn: () => latest.current.signedIn(),
        open: (path) => latest.current.open(path),
        remember: (path) => latest.current.remember(path),
      }),
    [],
  );
}
