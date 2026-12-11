import { createSession, type Session } from '@hsp/shared/auth';

const HINT_KEY = 'hsp.hadSession';
export const AUTH_CHANNEL = 'hsp-auth';
export const REFRESH_LOCK = 'hsp-refresh';

/** A flag without any secret that says "this device had a session", so the login page can say "Please log in again" (AC-2.3). */
const hint = {
  get(): boolean {
    try {
      return window.localStorage.getItem(HINT_KEY) === '1';
    } catch {
      return false;
    }
  },
  set(): void {
    try {
      window.localStorage.setItem(HINT_KEY, '1');
    } catch {
      /* private mode: no hint, the login page just does not say "log in again" */
    }
  },
  clear(): void {
    try {
      window.localStorage.removeItem(HINT_KEY);
    } catch {
      /* nothing to clear */
    }
  },
};

/**
 * Two tabs must not renew at the same moment with the same cookie. Web Locks lets them renew one after the other; a
 * browser without Web Locks relies on the 30 second reuse window of the server (design 6.2).
 */
export function withRefreshLock<T>(work: () => Promise<T>): Promise<T> {
  const locks = typeof navigator !== 'undefined' ? navigator.locks : undefined;
  return locks ? (locks.request(REFRESH_LOCK, work) as Promise<T>) : work();
}

/** The session of the web app: the renewal token is the cookie, which scripts cannot read (AC-2.8). */
export function createWebSession(options: {
  renewCall: Parameters<typeof createSession>[0]['renewCall'];
  onPersonChanged?: () => void;
}): Session {
  return createSession({
    client: 'WEB',
    renewCall: options.renewCall,
    hint,
    lock: withRefreshLock,
    onPersonChanged: () => options.onPersonChanged?.(),
  });
}
