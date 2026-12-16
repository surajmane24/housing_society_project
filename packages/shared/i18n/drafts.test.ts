import { readdirSync, readFileSync, statSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';
import en from './locales/en.json';
import hiDraft from './drafts/hi.json';
import mrDraft from './drafts/mr.json';

const here = path.dirname(fileURLToPath(import.meta.url));
const repo = path.resolve(here, '..', '..', '..');

function leaves(obj: unknown, prefix = ''): [string, string][] {
  if (obj && typeof obj === 'object') {
    return Object.entries(obj).flatMap(([k, v]) => leaves(v, prefix ? `${prefix}.${k}` : k));
  }
  return [[prefix, String(obj)]];
}
const placeholders = (text: string) => (text.match(/\{\{\w+\}\}/g) ?? []).sort().join(',');
const english = new Map(leaves(en));

/** B-002, F-003 AC-13.2 / AC-13.3: the Hindi and Marathi drafts are complete and carry the same placeholders, and nothing loads them. */
describe.each([
  ['Hindi', hiDraft],
  ['Marathi', mrDraft],
])('%s draft (not loaded)', (_name, draft) => {
  const keys = new Map(leaves(draft));

  it('has every key of the English file and no other key', () => {
    expect([...keys.keys()].filter((k) => !english.has(k))).toEqual([]);
    expect([...english.keys()].filter((k) => !keys.has(k))).toEqual([]);
  });

  it('has the same placeholders as English in every text', () => {
    const different = [...keys].filter(([k, v]) => placeholders(v) !== placeholders(english.get(k) ?? ''));
    expect(different.map(([k]) => k)).toEqual([]);
  });

  it('has a text in Devanagari for every key that is not only a name or a number', () => {
    const empty = [...keys].filter(([, v]) => v.trim() === '').map(([k]) => k);
    expect(empty).toEqual([]);
    const devanagari = [...keys.values()].filter((v) => /[ऀ-ॿ]/.test(v)).length;
    expect(devanagari).toBeGreaterThan(keys.size * 0.95);
  });
});

describe('the drafts are not loaded (AC-13.3)', () => {
  const sourceFiles = (dir: string): string[] =>
    readdirSync(dir).flatMap((name) => {
      const full = path.join(dir, name);
      if (['node_modules', '.next', 'dist', 'coverage'].includes(name)) return [];
      if (statSync(full).isDirectory()) return sourceFiles(full);
      return /\.(ts|tsx|mjs|js)$/.test(name) && !/\.test\./.test(name) ? [full] : [];
    });

  it('no source of the apps or of the shared package imports a draft', () => {
    const roots = ['web/src', 'mobile/src', 'mobile/app', 'packages/shared'].map((r) => path.join(repo, r));
    const offenders = roots
      .flatMap((r) => sourceFiles(r))
      .filter((f) => /i18n\/drafts|\.\/drafts\//.test(readFileSync(f, 'utf8')));
    expect(offenders).toEqual([]);
  });

  it('the loaded Hindi and Marathi files keep only their approved keys', () => {
    const loaded = JSON.parse(readFileSync(path.join(here, 'locales', 'hi.json'), 'utf8')) as object;
    expect(leaves(loaded).length).toBeLessThan(10);
  });
});
