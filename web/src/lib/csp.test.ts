import { describe, expect, it } from 'vitest';
import { apiOriginOf, buildCsp } from './csp';

describe('content security policy (AC-8.1, SEC-7)', () => {
  const csp = buildCsp({ nonce: 'abc', apiOrigin: 'http://localhost:8080', development: false });

  it('forbids embedding, objects and a base tag, and lets only nonce scripts run', () => {
    expect(csp).toContain("frame-ancestors 'none'");
    expect(csp).toContain("object-src 'none'");
    expect(csp).toContain("base-uri 'none'");
    expect(csp).toContain("script-src 'self' 'nonce-abc' 'strict-dynamic'");
    expect(csp).not.toContain("'unsafe-eval'");
    expect(csp).not.toMatch(/script-src[^;]*'unsafe-inline'/);
  });

  it('allows connections to this site and the API only', () => {
    expect(csp).toContain("connect-src 'self' http://localhost:8080");
    expect(csp).not.toContain('ws:');
  });

  it('adds eval and web sockets in development only', () => {
    const dev = buildCsp({ nonce: 'abc', apiOrigin: 'http://localhost:8080', development: true });
    expect(dev).toContain("'unsafe-eval'");
    expect(dev).toContain('ws:');
  });

  it('cuts the API address down to its origin and refuses nonsense', () => {
    expect(apiOriginOf('https://api.example.com/api/v1')).toBe('https://api.example.com');
    expect(apiOriginOf('not a url')).toBe("'none'");
  });
});
