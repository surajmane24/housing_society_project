import { describe, expect, it, vi } from 'vitest';
import { ApiError, createHspClient } from './index';

const json = (status: number, body: unknown, headers: Record<string, string> = {}) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': status >= 400 ? 'application/problem+json' : 'application/json', ...headers },
  });

function clientWith(fetchImpl: (r: Request) => Promise<Response>, extra = {}) {
  const fetch = vi.fn(fetchImpl);
  return {
    fetch,
    client: createHspClient({
      baseUrl: 'http://api.test/',
      fetch: fetch as unknown as typeof globalThis.fetch,
      ...extra,
    }),
  };
}

describe('createHspClient', () => {
  it('returns typed data on 200 and calls the right URL (base slash trimmed)', async () => {
    const { client, fetch } = clientWith(async () => json(200, { status: 'UP' }));
    const { data } = await client.GET('/actuator/health');
    expect(data?.status).toBe('UP');
    expect(fetch.mock.calls[0]![0].url).toBe('http://api.test/actuator/health');
  });

  it('maps problem+json to ApiError with field errors (AC-6.5)', async () => {
    const body = {
      type: 'urn:hsp:problem:validation-failed',
      title: 'Validation failed',
      status: 400,
      detail: '1 field is invalid',
      code: 'VALIDATION_FAILED',
      requestId: 'rid-1',
      fieldErrors: [{ field: 'name', messageKey: 'validation.required', message: 'Name is required' }],
    };
    const { client } = clientWith(async () => json(400, body));
    const err = await client.GET('/actuator/health').catch((e: unknown) => e);
    expect(err).toBeInstanceOf(ApiError);
    const e = err as ApiError;
    expect([e.status, e.code, e.message, e.requestId]).toEqual([
      400,
      'VALIDATION_FAILED',
      '1 field is invalid',
      'rid-1',
    ]);
    expect(e.fieldErrors).toEqual([{ field: 'name', messageKey: 'validation.required', message: 'Name is required' }]);
  });

  it('non-JSON error body still gives an ApiError and keeps the request id header', async () => {
    const { client } = clientWith(
      async () => new Response('<html>bad gateway</html>', { status: 502, headers: { 'X-Request-Id': 'rid-9' } }),
    );
    const e = (await client.GET('/actuator/health').catch((x: unknown) => x)) as ApiError;
    expect([e.status, e.code, e.requestId]).toEqual([502, 'UNKNOWN_ERROR', 'rid-9']);
  });

  it('network failure becomes NETWORK_ERROR with status 0 (AC-7.2)', async () => {
    const { client } = clientWith(async () => {
      throw new TypeError('Failed to fetch');
    });
    const e = (await client.GET('/actuator/health').catch((x: unknown) => x)) as ApiError;
    expect(e).toBeInstanceOf(ApiError);
    expect([e.status, e.code, e.isNetworkError]).toEqual([0, 'NETWORK_ERROR', true]);
  });

  it('sets Authorization when a token exists, and not otherwise (AC-6.4)', async () => {
    const withToken = clientWith(async () => json(200, { status: 'UP' }), { getAccessToken: async () => 'abc' });
    await withToken.client.GET('/actuator/health');
    expect(withToken.fetch.mock.calls[0]![0].headers.get('Authorization')).toBe('Bearer abc');
    const without = clientWith(async () => json(200, { status: 'UP' }), { getAccessToken: () => null });
    await without.client.GET('/actuator/health');
    expect(without.fetch.mock.calls[0]![0].headers.has('Authorization')).toBe(false);
  });

  it('sends Accept-Language', async () => {
    const { client, fetch } = clientWith(async () => json(200, { status: 'UP' }), { getLanguage: () => 'mr' });
    await client.GET('/actuator/health');
    expect(fetch.mock.calls[0]![0].headers.get('Accept-Language')).toBe('mr');
  });
});

describe('createHspClient with a session (AC-2.2, trap 5, ADR-006)', () => {
  const makeSession = (initial: string | null, renewTo: string | null = 'new-token') => {
    let token = initial;
    return {
      getAccessToken: () => token,
      renew: vi.fn(async () => {
        if (renewTo === null) return false;
        token = renewTo;
        return true;
      }),
    };
  };

  it('a protected call: 401, one renewal, one repeat with the new token', async () => {
    const session = makeSession('old-token');
    const seen: Array<{ auth: string | null; body: string }> = [];
    const { client, fetch } = clientWith(
      async (r) => {
        seen.push({ auth: r.headers.get('Authorization'), body: await r.clone().text() });
        return seen.length === 1 ? json(401, { code: 'UNAUTHORIZED', detail: 'no' }) : json(200, { name: 'Asha' });
      },
      { session },
    );
    const { data } = await client.POST('/api/v1/me/activation', { body: { name: 'Asha', language: 'en', version: 3 } });
    expect(data).toEqual({ name: 'Asha' });
    expect(fetch).toHaveBeenCalledTimes(2);
    expect(session.renew).toHaveBeenCalledTimes(1);
    expect(seen.map((s) => s.auth)).toEqual(['Bearer old-token', 'Bearer new-token']);
    expect(seen[1]!.body).toBe(seen[0]!.body);
    expect(seen[1]!.body).toContain('"version":3');
  });

  it('when the renewal fails the original 401 is thrown, without a second request', async () => {
    const session = makeSession('old-token', null);
    const { client, fetch } = clientWith(async () => json(401, { code: 'UNAUTHORIZED', detail: 'no' }), { session });
    const e = (await client.GET('/api/v1/me').catch((x: unknown) => x)) as ApiError;
    expect([e.status, e.code]).toEqual([401, 'UNAUTHORIZED']);
    expect(fetch).toHaveBeenCalledTimes(1);
  });

  it('if the repeated request fails again it is thrown as an ApiError (only one repeat)', async () => {
    const session = makeSession('old-token');
    const { client, fetch } = clientWith(async () => json(401, { code: 'UNAUTHORIZED', detail: 'no' }), { session });
    const e = (await client.GET('/api/v1/me').catch((x: unknown) => x)) as ApiError;
    expect(e.status).toBe(401);
    expect(fetch).toHaveBeenCalledTimes(2);
    expect(session.renew).toHaveBeenCalledTimes(1);
  });

  it('does not repeat a request that carried no token', async () => {
    const session = makeSession(null);
    const { client, fetch } = clientWith(async () => json(401, { code: 'UNAUTHORIZED', detail: 'no' }), { session });
    await client.GET('/api/v1/me').catch(() => undefined);
    expect(fetch).toHaveBeenCalledTimes(1);
    expect(session.renew).not.toHaveBeenCalled();
  });

  it('never sends an Authorization header to the public auth calls, and never repeats them', async () => {
    const session = makeSession('stale-token');
    const { client, fetch } = clientWith(async () => json(401, { code: 'UNAUTHORIZED', detail: 'no' }), { session });
    await client.POST('/api/v1/auth/refresh').catch(() => undefined);
    await client
      .POST('/api/v1/auth/login', {
        body: {
          codeRequestId: '11111111-1111-4111-8111-111111111111',
          mobile: '9876543210',
          code: '123456',
          client: 'WEB',
        },
      })
      .catch(() => undefined);
    await client.POST('/api/v1/auth/otp', { body: { mobile: '9876543210' } }).catch(() => undefined);
    expect(fetch).toHaveBeenCalledTimes(3);
    for (const call of fetch.mock.calls) expect(call[0].headers.has('Authorization')).toBe(false);
    expect(session.renew).not.toHaveBeenCalled();
  });

  it('web: cookies only on the auth paths', async () => {
    const { client, fetch } = clientWith(async () => json(200, { ok: true }), { credentialsForAuthPaths: true });
    await client.POST('/api/v1/auth/refresh');
    await client.GET('/api/v1/me');
    expect(fetch.mock.calls[0]![0].credentials).toBe('include');
    expect(fetch.mock.calls[1]![0].credentials).not.toBe('include');
  });

  it('keeps the extra properties of a problem in details', async () => {
    const { client } = clientWith(async () => json(400, { code: 'OTP_INCORRECT', detail: 'x', triesLeft: 3 }));
    const e = (await client
      .POST('/api/v1/auth/login', {
        body: {
          codeRequestId: '11111111-1111-4111-8111-111111111111',
          mobile: '9876543210',
          code: '123456',
          client: 'WEB',
        },
      })
      .catch((x: unknown) => x)) as ApiError;
    expect(e.details).toEqual({ triesLeft: 3 });
  });
});
