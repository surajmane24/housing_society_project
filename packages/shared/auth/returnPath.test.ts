import { describe, expect, it } from 'vitest';
import { safeReturnPath } from './returnPath';

describe('safeReturnPath (AC-2.3)', () => {
  it.each(['/people', '/people/123?tab=a#x', '/profile', '/', '/a/../people', '/people/a.b'])(
    'keeps the own path %s',
    (p) => {
      expect(safeReturnPath(p)).toBe(p);
    },
  );

  it.each([
    '//evil.example',
    '//evil.example/path',
    '/\\evil.example',
    '\\\\evil.example',
    'https://evil.example',
    'http://localhost:3000/x',
    'javascript:alert(1)',
    'people',
    '',
    '/people\nSet-Cookie: x=y',
    '/pe\tople',
    '/login',
    '/login?next=/people',
    '/welcome',
    '/..//evil.example',
    '/.//evil.example',
    '/a/..//evil.example',
    '/%2e%2e//evil.example',
    '/%2E/%2e//evil.example',
    '/people/../login',
    '/./welcome',
  ])('refuses %j', (p) => {
    expect(safeReturnPath(p)).toBe('/');
  });

  it('handles missing values', () => {
    expect(safeReturnPath(null)).toBe('/');
    expect(safeReturnPath(undefined)).toBe('/');
  });
});
