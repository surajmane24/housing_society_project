import { describe, expect, it } from 'vitest';
import { ApiError } from '../api/errors';
import { createSession, type TokenResult } from './session';

/**
 * Tester, F-002 fix round, F-002/BUG-3. The browser's `navigator.locks.request(name, callback)` CALLS the callback with
 * the Lock object as its first argument. `createSession` passes `renewOnce(afterRateLimit = false)` as that callback, so on
 * the web the Lock object lands in `afterRateLimit`, is truthy, and the "wait and renew once more" after a 429 never
 * happens (design 14.4 point 5). The developer's test uses a lock that passes no argument, so it did not see this.
 * `it.fails` keeps the suite green while the bug exists and turns red when it is fixed: then change it to `it`.
 */
const tokens = (n: number): TokenResult => ({ accessToken: `access-${n}`, expiresInSeconds: 600, personId: 'p1' });
const tooOften = () =>
  new ApiError({ status: 429, code: 'RATE_LIMITED', message: 'slow down', details: { retryAfterSeconds: 1 } });

/** A lock like the real one: it hands a Lock object to the callback. */
const browserLikeLock = <T>(work: (lock: object) => Promise<T>) => work({ name: 'hsp-refresh', mode: 'exclusive' });

describe('a 429 on renewal with a lock that behaves like navigator.locks (F-002/BUG-3)', () => {
  it.fails('waits and renews once more, as without a lock', async () => {
    let call = 0;
    const s = createSession({
      client: 'WEB',
      lock: browserLikeLock as never,
      renewCall: async () => {
        if (++call === 1) throw tooOften();
        return tokens(2);
      },
      timers: { setTimeout: (fn) => (fn(), 0), clearTimeout: () => undefined },
    });
    await s.start();
    expect(call).toBe(2);
    expect(s.getState()).toEqual({ status: 'signedIn', personId: 'p1' });
  });

  it('at least never signs out on a 429 (this part works today)', async () => {
    const s = createSession({
      client: 'WEB',
      lock: browserLikeLock as never,
      renewCall: async () => {
        throw tooOften();
      },
      timers: { setTimeout: (fn) => (fn(), 0), clearTimeout: () => undefined },
    });
    await s.start();
    expect(s.getState().status).not.toBe('signedOut');
  });
});
