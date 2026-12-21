import { afterEach, describe, expect, it, vi } from 'vitest';
import { newRequestKey } from './requestKey';

const V4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

describe('newRequestKey', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('uses crypto.randomUUID when it exists', () => {
    vi.stubGlobal('crypto', { randomUUID: () => '11111111-1111-4111-8111-111111111111' });
    expect(newRequestKey()).toBe('11111111-1111-4111-8111-111111111111');
  });

  it('makes a version 4 UUID from getRandomValues when there is no randomUUID', () => {
    vi.stubGlobal('crypto', {
      getRandomValues: (a: Uint8Array) => {
        a.fill(255);
        return a;
      },
    });
    expect(newRequestKey()).toMatch(V4);
  });

  it('makes a version 4 UUID from Math.random when there is no crypto at all', () => {
    vi.stubGlobal('crypto', undefined);
    const keys = new Set(Array.from({ length: 50 }, () => newRequestKey()));
    expect(keys.size).toBe(50);
    for (const k of keys) expect(k).toMatch(V4);
  });
});
