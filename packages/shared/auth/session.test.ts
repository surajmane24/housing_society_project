import { describe, expect, it, vi } from 'vitest';
import { ApiError } from '../api/errors';
import { createSession, type RefreshTokenStore, type SessionOptions, type TokenResult } from './session';

const tokens = (n: number, extra: Partial<TokenResult> = {}): TokenResult => ({
  accessToken: `access-${n}`,
  expiresInSeconds: 600,
  personId: 'p1',
  ...extra,
});
const unauthorized = () => new ApiError({ status: 401, code: 'UNAUTHORIZED', message: 'no' });
const networkDown = () => new ApiError({ status: 0, code: 'NETWORK_ERROR', message: 'down' });
const tooOften = () =>
  new ApiError({ status: 429, code: 'RATE_LIMITED', message: 'slow down', details: { retryAfterSeconds: 1 } });
const serverDown = () => new ApiError({ status: 503, code: 'INTERNAL_ERROR', message: 'down' });

function memoryStore(initial: string | null = null): RefreshTokenStore & { value: string | null; log: string[] } {
  const s = {
    value: initial,
    log: [] as string[],
    get: async () => s.value,
    set: async (t: string) => {
      s.log.push(`set:${t}`);
      s.value = t;
    },
    clear: async () => {
      s.log.push('clear');
      s.value = null;
    },
  };
  return s;
}

function web(overrides: Partial<SessionOptions> = {}) {
  return createSession({ client: 'WEB', renewCall: async () => tokens(1), ...overrides });
}

describe('createSession (AC-2.1, 2.2, 2.3, E-2)', () => {
  it('starts as "starting" and signs in when the renewal works (web, cookie)', async () => {
    const renewCall = vi.fn(async () => tokens(1));
    const s = web({ renewCall });
    expect(s.getState()).toEqual({ status: 'starting' });
    await s.start();
    expect(s.getState()).toEqual({ status: 'signedIn', personId: 'p1' });
    expect(s.getAccessToken()).toBe('access-1');
    expect(renewCall).toHaveBeenCalledWith(undefined);
  });

  it('runs one renewal for parallel callers (two renewals at the same moment, AC-2.2)', async () => {
    let calls = 0;
    let release!: () => void;
    const gate = new Promise<void>((r) => (release = r));
    const s = web({
      renewCall: async () => {
        calls += 1;
        await gate;
        return tokens(calls);
      },
    });
    const all = Promise.all([s.renew(), s.renew(), s.renew()]);
    release();
    expect(await all).toEqual([true, true, true]);
    expect(calls).toBe(1);
    // and a later renewal runs again
    release();
    await s.renew();
    expect(calls).toBe(2);
  });

  it('runs renewals inside the lock, one after the other (two tabs)', async () => {
    const order: string[] = [];
    const lock = async <T>(work: () => Promise<T>) => {
      order.push('lock');
      const r = await work();
      order.push('unlock');
      return r;
    };
    const s = web({
      lock,
      renewCall: async () => {
        order.push('call');
        return tokens(1);
      },
    });
    await s.renew();
    expect(order).toEqual(['lock', 'call', 'unlock']);
  });

  it('a 401 on renewal signs out; the reason is "none" for a device that never had a session', async () => {
    const s = web({
      renewCall: async () => {
        throw unauthorized();
      },
    });
    await s.start();
    expect(s.getState()).toEqual({ status: 'signedOut', reason: 'none' });
    expect(s.getAccessToken()).toBeNull();
  });

  it('a 429 on renewal does not sign out: it waits, renews once more and signs in (many tabs, design 14.4)', async () => {
    const waits: number[] = [];
    let call = 0;
    const s = web({
      renewCall: async () => {
        if (++call === 1) throw tooOften();
        return tokens(2);
      },
      timers: {
        setTimeout: (fn, ms) => {
          waits.push(ms);
          fn();
          return 0;
        },
        clearTimeout: () => undefined,
      },
    });
    await s.start();
    expect(s.getState()).toEqual({ status: 'signedIn', personId: 'p1' });
    expect(call).toBe(2);
    expect(waits[0]).toBe(1000);
  });

  it('two 429 in a row are "unreachable" (Try again), never signed out, and the mobile token is kept', async () => {
    const store = memoryStore('refresh-0');
    const s = createSession({
      client: 'MOBILE',
      renewCall: async () => {
        throw tooOften();
      },
      refreshTokenStore: store,
      timers: { setTimeout: (fn) => (fn(), 0), clearTimeout: () => undefined },
    });
    await s.start();
    expect(s.getState()).toEqual({ status: 'unreachable' });
    expect(store.value).toBe('refresh-0');
    expect(store.log).not.toContain('clear');
  });

  it('a 401 on a device that had a session says "expired" (Please log in again, AC-2.3)', async () => {
    let hint = true;
    const s = web({
      hint: { get: () => hint, set: () => (hint = true), clear: () => (hint = false) },
      renewCall: async () => {
        throw unauthorized();
      },
    });
    await s.start();
    expect(s.getState()).toEqual({ status: 'signedOut', reason: 'expired' });
    expect(hint).toBe(false);
  });

  it('no network or a server error at start is "unreachable", not signed out (E-2)', async () => {
    for (const error of [networkDown(), serverDown()]) {
      const s = web({
        renewCall: async () => {
          throw error;
        },
      });
      await s.start();
      expect(s.getState()).toEqual({ status: 'unreachable' });
    }
  });

  it('after the failure, "Try again" (start) can still sign in', async () => {
    let fail = true;
    const s = web({
      renewCall: async () => {
        if (fail) throw networkDown();
        return tokens(2);
      },
    });
    await s.start();
    expect(s.getState().status).toBe('unreachable');
    fail = false;
    await s.start();
    expect(s.getState()).toEqual({ status: 'signedIn', personId: 'p1' });
  });

  it('a network failure during a later renewal keeps the person signed in', async () => {
    let fail = false;
    const s = web({
      renewCall: async () => {
        if (fail) throw networkDown();
        return tokens(1);
      },
    });
    await s.start();
    fail = true;
    expect(await s.renew()).toBe(false);
    expect(s.getState()).toEqual({ status: 'signedIn', personId: 'p1' });
    expect(s.getAccessToken()).toBe('access-1');
  });

  it('renews 30 seconds before the access token ends', async () => {
    vi.useFakeTimers();
    try {
      const renewCall = vi.fn(async () => tokens(renewCall.mock.calls.length + 1));
      const s = web({ renewCall });
      await s.signIn(tokens(0));
      await vi.advanceTimersByTimeAsync(569_000);
      expect(renewCall).not.toHaveBeenCalled();
      await vi.advanceTimersByTimeAsync(2_000);
      expect(renewCall).toHaveBeenCalledTimes(1);
      expect(s.getAccessToken()).toBe('access-2');
    } finally {
      vi.useRealTimers();
    }
  });

  it('tells the app when a renewal answers for another person (another login in a second tab)', async () => {
    const onPersonChanged = vi.fn();
    let person = 'p1';
    const s = web({ onPersonChanged, renewCall: async () => tokens(1, { personId: person }) });
    await s.start();
    person = 'p2';
    await s.renew();
    expect(onPersonChanged).toHaveBeenCalledWith('p1', 'p2');
  });

  it('signOut forgets the token, calls the hook and clears the hint (AC-2.4)', async () => {
    const onSignedOut = vi.fn();
    const clear = vi.fn();
    const s = web({ onSignedOut, hint: { get: () => true, set: () => {}, clear } });
    await s.signIn(tokens(1));
    await s.signOut();
    expect(s.getAccessToken()).toBeNull();
    expect(s.getState()).toEqual({ status: 'signedOut', reason: 'loggedOut' });
    expect(onSignedOut).toHaveBeenCalledWith('loggedOut');
    expect(clear).toHaveBeenCalled();
  });

  it('notifies subscribers and stops after unsubscribe', async () => {
    const s = web();
    const listener = vi.fn();
    const off = s.subscribe(listener);
    await s.start();
    expect(listener).toHaveBeenCalled();
    const count = listener.mock.calls.length;
    off();
    await s.signOut();
    expect(listener.mock.calls.length).toBe(count);
  });
});

describe('createSession on mobile (AC-2.8)', () => {
  it('with no stored token it is signed out without calling the server', async () => {
    const renewCall = vi.fn();
    const s = createSession({ client: 'MOBILE', renewCall, refreshTokenStore: memoryStore() });
    await s.start();
    expect(s.getState()).toEqual({ status: 'signedOut', reason: 'none' });
    expect(renewCall).not.toHaveBeenCalled();
  });

  it('renews with the stored token and saves the new token BEFORE the new access token is used', async () => {
    const store = memoryStore('old-token');
    const s = createSession({
      client: 'MOBILE',
      refreshTokenStore: store,
      renewCall: async (token) => {
        expect(token).toBe('old-token');
        return tokens(1, { refreshToken: 'new-token' });
      },
    });
    const seenDuringSet: Array<string | null> = [];
    const originalSet = store.set;
    store.set = async (t) => {
      seenDuringSet.push(s.getAccessToken());
      await originalSet(t);
    };
    await s.start();
    expect(seenDuringSet).toEqual([null]);
    expect(store.value).toBe('new-token');
    expect(s.getAccessToken()).toBe('access-1');
  });

  it('a refused stored token signs out and deletes it; an unreachable server keeps it', async () => {
    const refused = memoryStore('t');
    const a = createSession({
      client: 'MOBILE',
      refreshTokenStore: refused,
      renewCall: async () => {
        throw unauthorized();
      },
    });
    await a.start();
    expect(a.getState()).toEqual({ status: 'signedOut', reason: 'expired' });
    expect(refused.value).toBeNull();

    const kept = memoryStore('t');
    const b = createSession({
      client: 'MOBILE',
      refreshTokenStore: kept,
      renewCall: async () => {
        throw networkDown();
      },
    });
    await b.start();
    expect(b.getState().status).toBe('unreachable');
    expect(kept.value).toBe('t');
  });

  it('logout deletes the stored token', async () => {
    const store = memoryStore('t');
    const s = createSession({
      client: 'MOBILE',
      refreshTokenStore: store,
      renewCall: async () => tokens(1, { refreshToken: 'n' }),
    });
    await s.start();
    await s.signOut();
    expect(store.value).toBeNull();
    expect(store.log.at(-1)).toBe('clear');
  });
});
