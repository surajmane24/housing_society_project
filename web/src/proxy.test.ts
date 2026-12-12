import { describe, expect, it } from 'vitest';
import { config } from './proxy';

/** SEC-19 (a): which paths get the content security policy. The matcher is a path expression; a plain regex shows the same. */
const source = config.matcher[0]!.source;
const covered = (path: string) => new RegExp(`^${source}$`).test(path);

describe('proxy matcher (SEC-19)', () => {
  it.each([
    '/',
    '/login',
    '/profile',
    '/apix',
    '/api-keys',
    '/api',
    '/favicon.icox',
    '/_next/staticx',
    '/_next/imagefoo',
    '/people/api/x',
  ])('gives %s the policy', (path) => expect(covered(path)).toBe(true));

  it.each(['/api/v1/me', '/_next/static/chunks/a.js', '/_next/image', '/favicon.ico'])('leaves %s out', (path) =>
    expect(covered(path)).toBe(false),
  );
});
