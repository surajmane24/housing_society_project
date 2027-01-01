import { describe, expect, it } from 'vitest';
import en from './locales/en.json';
import hi from './locales/hi.json';
import mr from './locales/mr.json';

function leaves(obj: unknown, prefix = ''): [string, string][] {
  if (obj && typeof obj === 'object') {
    return Object.entries(obj).flatMap(([k, v]) => leaves(v, prefix ? `${prefix}.${k}` : k));
  }
  return [[prefix, String(obj)]];
}
const placeholders = (text: string) => (text.match(/\{\{\w+\}\}/g) ?? []).sort().join(',');
const english = new Map(leaves(en));

/** B-002, F-003 AC-13.2 / AC-13.3: the loaded Hindi and Marathi files (approved by the product owner, 2026-12-17) are complete and carry the same placeholders as English. */
describe.each([
  ['Hindi', hi],
  ['Marathi', mr],
])('%s file (loaded, approved)', (_name, file) => {
  const keys = new Map(leaves(file));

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

/** F-012.1 15.8: whoever records a statement is told that leaving the page stops it, loses nothing, and with which button it goes on. */
it.each([
  ['English', en],
  ['Hindi', hi],
  ['Marathi', mr],
])('%s: "keep this page open" names the button that goes on', (_name, file) => {
  const text = file.statements.run.keepOpen;
  expect(text).toContain(`"${file.statements.record.button}"`);
  expect(text.match(/[.।](?= |$)/g)).toHaveLength(3);
});
