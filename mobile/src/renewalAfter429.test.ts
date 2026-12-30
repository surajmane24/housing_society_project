import { createHspClient, renewWithToken } from '@hsp/shared/api';
import { createSession } from '@hsp/shared/auth';
import { json } from '@/test/server';
import { memoryTokenStore } from '@/test/memoryTokenStore';

/**
 * B-007, point O-4 (AC-B007.1): the session of the phone with its real client. The renewal is answered with 429, and while it waits another part of the
 * app stores a new renewal token. The one more try sends the token that is stored NOW; with the old one the server would end the session.
 * This is no device check (DC-1 to DC-17 stay open).
 */
function phone(whileItWaits: (store: ReturnType<typeof memoryTokenStore>) => Promise<void>) {
  const store = memoryTokenStore('renewal-0');
  const sent: string[] = [];
  const waits: number[] = [];
  const client = createHspClient({
    baseUrl: 'http://api.test',
    fetch: (async (request: Request) => {
      const token = ((await request.json()) as { refreshToken: string }).refreshToken;
      sent.push(token);
      if (sent.length === 1) return json({ code: 'RATE_LIMITED', status: 429, detail: 'x', retryAfterSeconds: 2 }, 429);
      // the server knows only the newest token; an older one was used already
      return token === 'renewal-1'
        ? json({ accessToken: 'access-2', refreshToken: 'renewal-2', expiresInSeconds: 600, personId: 'p1' })
        : json({ code: 'UNAUTHORIZED', status: 401, detail: 'x' }, 401);
    }) as typeof fetch,
  });
  const signedOut = jest.fn();
  const session = createSession({
    client: 'MOBILE',
    refreshTokenStore: store,
    renewCall: (token) => renewWithToken(client, token),
    onSignedOut: signedOut,
    timers: {
      setTimeout: (fn, ms) => {
        waits.push(ms);
        if (waits.length === 1) void whileItWaits(store).then(fn);
        return 0;
      },
      clearTimeout: () => undefined,
    },
  });
  return { session, store, sent, waits, signedOut };
}

describe('the renewal of the phone after a 429 (B-007 O-4)', () => {
  it('uses the token that is stored now, and the session lives', async () => {
    const p = phone((store) => store.set('renewal-1'));
    await p.session.start();
    expect(p.sent).toEqual(['renewal-0', 'renewal-1']);
    expect(p.waits[0]).toBe(2000);
    expect(p.session.getState()).toEqual({ status: 'signedIn', personId: 'p1' });
    expect(p.session.getAccessToken()).toBe('access-2');
    expect(p.store.value()).toBe('renewal-2');
    expect(p.signedOut).not.toHaveBeenCalled();
  });

  it('would end the session with the old token: the server of this test refuses it', async () => {
    const p = phone(async () => undefined);
    await p.session.start();
    expect(p.sent).toEqual(['renewal-0', 'renewal-0']);
    expect(p.session.getState()).toEqual({ status: 'signedOut', reason: 'expired' });
  });

  it('does not log in again when somebody logged out while it waited', async () => {
    const p = phone((store) => store.clear());
    await p.session.start();
    expect(p.sent).toEqual(['renewal-0']);
    expect(p.session.getState().status).toBe('signedOut');
  });
});
