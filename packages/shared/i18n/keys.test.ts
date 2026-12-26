import { readdirSync, readFileSync, statSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';
import en from './locales/en.json';
import hi from './locales/hi.json';
import mr from './locales/mr.json';

const repo = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..', '..');

function files(dir: string): string[] {
  if (!statSync(dir, { throwIfNoEntry: false })?.isDirectory()) return [];
  return readdirSync(dir).flatMap((name) => {
    const full = path.join(dir, name);
    if (statSync(full).isDirectory())
      return ['node_modules', '.next', 'dist', 'coverage', 'e2e', 'test'].includes(name) ? [] : files(full);
    return /\.(ts|tsx)$/.test(name) && !/\.test\.|\.d\.ts$/.test(name) ? [full] : [];
  });
}

function leafKeys(obj: unknown, prefix = ''): string[] {
  if (obj && typeof obj === 'object') {
    return Object.entries(obj).flatMap(([k, v]) => leafKeys(v, prefix ? `${prefix}.${k}` : k));
  }
  return [prefix];
}
// B-079: built once for a run of this file; building it again for every key took most of the 5 seconds a test may take
const enKeys = leafKeys(en);
const enKeySet = new Set(enKeys);
const has = (key: string) => enKeySet.has(key);
const hasPrefix = (prefix: string) => enKeys.some((k) => k.startsWith(prefix));

describe('texts (AC-8.8)', () => {
  const sources = [
    ...files(path.join(repo, 'web/src')),
    ...files(path.join(repo, 'mobile/src')),
    ...files(path.join(repo, 'mobile/app')),
    ...files(path.join(repo, 'packages/shared/api')),
    ...files(path.join(repo, 'packages/shared/auth')),
    ...files(path.join(repo, 'packages/shared/validation')),
  ];
  const text = sources.map((f) => readFileSync(f, 'utf8')).join('\n');

  it('finds the source files', () => expect(sources.length).toBeGreaterThan(30));

  it('every translation key used in the code exists in the English file', () => {
    const literal = [
      ...text.matchAll(/\bt\(\s*'([a-zA-Z][\w.]*)'/g),
      ...text.matchAll(/(?:labelKey|error|messageKey):\s*'([a-zA-Z][\w]*\.[\w.]+)'/g),
    ].map((m) => m[1]!);
    const missing = [...new Set(literal)].filter((k) => !has(k));
    expect(missing).toEqual([]);
    expect(literal.length).toBeGreaterThan(40);
  });

  it('every key built from a pattern, such as roles.${role}, has its group in the English file', () => {
    const prefixes = [...text.matchAll(/\bt\(\s*`([a-zA-Z][\w.]*\.)\$\{/g)].map((m) => m[1]!);
    expect(prefixes.length).toBeGreaterThan(2);
    expect(prefixes.filter((p) => !hasPrefix(p))).toEqual([]);
  });

  it('Hindi and Marathi have no key that English lacks (a missing translation falls back to English, Q9)', () => {
    const orphans = [...leafKeys(hi), ...leafKeys(mr)].filter((k) => !has(k));
    expect(orphans).toEqual([]);
  });

  it('no English text is hard-coded in the screens', () => {
    const screens = sources.filter((f) => /components[\\/](auth|home|profile|layout|form)[\\/]/.test(f));
    const offenders = screens.filter((f) => />\s*[A-Z][a-z]+(?: [a-z]+)+\s*</.test(readFileSync(f, 'utf8')));
    expect(offenders).toEqual([]);
  });
});
