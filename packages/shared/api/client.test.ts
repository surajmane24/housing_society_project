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
