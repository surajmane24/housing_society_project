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

/**
 * TESTER (F-010 round 3, BUG-3): a text that was saved with the wrong encoding shows as "à¤..." (UTF-8 read as Latin-1 and written
 * again). The key-parity test does not see it. Today the 14 `emailConfirm` texts of hi and mr are in this state. Switch this test on
 * (change `it.skip` to `it`) when the texts are fixed; it stays as a guard against the next one.
 */
describe.each([
  ['English', en],
  ['Hindi', hi],
  ['Marathi', mr],
])('%s file: no text with a broken encoding', (_name, file) => {
  it.skip('BUG-3: has no "Ã", "à¤", "à¥" or "â€" mojibake', () => {
    const broken = leaves(file)
      .filter(([, text]) => /Ã.|à¤|à¥|â€|Â[^\w\s]/.test(text))
      .map(([key]) => key);
    expect(broken).toEqual([]);
  });
});
