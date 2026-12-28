import { ApiError } from '../api/errors';

export type SessionClientType = 'WEB' | 'MOBILE';

/** What login and renewal give back (`TokenResponse` of the API). `refreshToken` is there for MOBILE only. */
export interface TokenResult {
  accessToken: string;
  expiresInSeconds: number;
  personId: string;
  refreshToken?: string | undefined;
  /** After a login on MOBILE: the marks of this device, one opaque text (F-025 AC-12.3, B-090). Web has it in a cookie that scripts cannot read. */
  deviceMark?: string | undefined;
}

export type SignedOutReason = 'none' | 'expired' | 'loggedOut';

export type SessionState =
  | { status: 'starting' }
  | { status: 'signedIn'; personId: string }
  | { status: 'signedOut'; reason: SignedOutReason }
  /** Start-up renewal failed because of the network or a server error: the person is NOT signed out (E-2). */
  | { status: 'unreachable' };

/** Where mobile keeps the renewal token: the phone's protected storage, never ordinary storage (AC-2.8). */
export interface RefreshTokenStore {
  get(): Promise<string | null>;
  set(token: string): Promise<void>;
  clear(): Promise<void>;
}

/**
 * Mobile keeps the marks of a known device (one for each of its last five people, B-090) in the same protected storage (F-025 AC-12.3). They are
 * one text of up to 219 characters that only the server makes and reads: store it and send it back as it is, never look inside. It is no login: it only gives this phone a few more
 * code requests when somebody else used up those of the number. So a log-out does not remove it.
 */
export interface DeviceMarkStore {
  get(): Promise<string | null>;
  set(mark: string): Promise<void>;
}

export interface SessionOptions {
  client: SessionClientType;
  /**
   * Calls `POST /auth/refresh`. Web: no argument, the cookie goes along. Mobile: the stored token. Must throw `ApiError`
   * (the shared client does).
   */
  renewCall: (refreshToken?: string) => Promise<TokenResult>;
  /** Mobile only. */
  refreshTokenStore?: RefreshTokenStore;
  /** Mobile only. */
  deviceMarkStore?: DeviceMarkStore;
  /**
   * A flag without any secret that says "this device had a session". It lets the login screen say "Please log in again"
   * (AC-2.3) after the session ended, when the cookie cannot be read. Web keeps it in localStorage.
   */
  hint?: { get(): boolean; set(): void; clear(): void };
  /** Web: `navigator.locks.request('hsp-refresh', work)`, so two tabs renew one after the other (AC-2.2). */
  lock?: <T>(work: () => Promise<T>) => Promise<T>;
  /** Renew this long before the access token ends. Default 30 seconds. */
  renewMarginSeconds?: number;
  onSignedOut?: (reason: SignedOutReason) => void;
  /** A renewal answered for another person than before (somebody logged in as someone else in another tab). */
  onPersonChanged?: (from: string, to: string) => void;
  /** Replaceable for tests. */
  timers?: { setTimeout: (fn: () => void, ms: number) => unknown; clearTimeout: (handle: unknown) => void };
}

export interface Session {
  getState(): SessionState;
  subscribe(listener: () => void): () => void;
  /** The access token, kept in memory only. */
  getAccessToken(): string | null;
  /** The text of the marks this phone sends with a code request and a login; null on web, and when there is none. Never fails. */
  getDeviceMark(): Promise<string | null>;
  /** Page load / app start: renews once with what the device holds, and says where we are. Also the "Try again" action. */
  start(): Promise<void>;
  /** After a successful login. */
  signIn(tokens: TokenResult): Promise<void>;
  /** One renewal at a time; parallel callers share it. True when there is a usable access token afterwards. */
  renew(): Promise<boolean>;
  /** Forgets everything on this device. Call it after the API logout (or when the API says the session is over). */
  signOut(reason?: SignedOutReason): Promise<void>;
}

/** 429: one renewal token was used too often. The session still lives; this is NOT "signed out" (design 14.4). */
const isRateLimited = (error: unknown): boolean => error instanceof ApiError && error.status === 429;

const isEnded = (error: unknown): boolean =>
  error instanceof ApiError && error.status >= 400 && error.status < 500 && !isRateLimited(error);

/** How long to wait before the one more try after a 429: what the server says, between 1 and 5 seconds. */
const waitAfterRateLimit = (error: unknown): number => {
  const said = error instanceof ApiError ? Number(error.details.retryAfterSeconds) : NaN;
  return Math.min(5, Math.max(1, Number.isFinite(said) ? said : 1)) * 1000;
};

/**
 * The login session of an app (design 6.1). The access token lives in memory only. It is renewed shortly before it
 * ends and after a 401. Only one renewal runs at a time. A renewal that the server refuses (4xx) signs out; no network
 * or a server error (5xx) does not (E-2): the person stays signed in and can try again. A 429 (the token was used too
 * often, for example by many tabs at once) does not sign out either: it waits what the server says, then renews once
 * more (on web the cookie is a new one by then). If that fails too, the answer is "unreachable" with "Try again".
 */
export function createSession(options: SessionOptions): Session {
  const margin = (options.renewMarginSeconds ?? 30) * 1000;
  const timers = options.timers ?? {
    setTimeout: (fn, ms) => setTimeout(fn, ms),
    clearTimeout: (h) => clearTimeout(h as never),
  };
  const store = options.refreshTokenStore;
  let state: SessionState = { status: 'starting' };
  let accessToken: string | null = null;
  let timer: unknown = null;
  let inflight: Promise<boolean> | null = null;
  let hadSession = false;
  const listeners = new Set<() => void>();

  const setState = (next: SessionState) => {
    state = next;
    listeners.forEach((l) => l());
  };

  const schedule = (expiresInSeconds: number) => {
    if (timer !== null) timers.clearTimeout(timer);
    timer = timers.setTimeout(() => void renew(), Math.max(0, expiresInSeconds * 1000 - margin));
  };

  async function apply(tokens: TokenResult): Promise<void> {
    if (options.client === 'MOBILE') {
      if (!tokens.refreshToken || !store) throw new Error('A mobile session needs a refresh token and a secure store');
      // save the new renewal token BEFORE the new access token is used: the old one may already be used up
      await store.set(tokens.refreshToken);
      if (tokens.deviceMark) {
        try {
          await options.deviceMarkStore?.set(tokens.deviceMark);
        } catch {
          // the login works without it
        }
      }
    }
    const before = state.status === 'signedIn' ? state.personId : null;
    accessToken = tokens.accessToken;
    hadSession = true;
    options.hint?.set();
    schedule(tokens.expiresInSeconds);
    setState({ status: 'signedIn', personId: tokens.personId });
    if (before && before !== tokens.personId) options.onPersonChanged?.(before, tokens.personId);
  }

  async function end(reason: SignedOutReason): Promise<void> {
    if (timer !== null) timers.clearTimeout(timer);
    timer = null;
    accessToken = null;
    hadSession = false;
    options.hint?.clear();
    if (store) await store.clear();
    setState({ status: 'signedOut', reason });
    options.onSignedOut?.(reason);
  }

  async function renewOnce(afterRateLimit = false): Promise<boolean> {
    const hadBefore = hadSession || (options.hint?.get() ?? false);
    let stored: string | null = null;
    if (options.client === 'MOBILE') {
      stored = store ? await store.get() : null;
      if (!stored) {
        await end('none');
        return false;
      }
      hadSession = true;
    }
    try {
      await apply(await options.renewCall(stored ?? undefined));
      return true;
    } catch (error) {
      if (isRateLimited(error) && !afterRateLimit) {
        await new Promise<void>((resolve) => timers.setTimeout(resolve, waitAfterRateLimit(error)));
        return renewOnce(true);
      }
      if (isEnded(error)) {
        await end(hadBefore || stored ? 'expired' : 'none');
      } else if (state.status !== 'signedIn') {
        setState({ status: 'unreachable' });
      }
      return false;
    }
  }

  function renew(): Promise<boolean> {
    if (!inflight) {
      const work = options.lock ? options.lock(() => renewOnce()) : renewOnce();
      inflight = work.finally(() => {
        inflight = null;
      });
    }
    return inflight;
  }

  return {
    getState: () => state,
    subscribe(listener) {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    getAccessToken: () => accessToken,
    async getDeviceMark() {
      try {
        return (await options.deviceMarkStore?.get()) ?? null;
      } catch {
        return null; // a code can be asked for without it
      }
    },
    async start() {
      setState({ status: 'starting' });
      await renew();
    },
    signIn: (tokens) => apply(tokens),
    renew,
    async signOut(reason = 'loggedOut') {
      await end(reason);
    },
  };
}
