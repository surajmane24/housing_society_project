import { readdirSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';

function leaves(obj: unknown, prefix = ''): [string, string][] {
  if (obj && typeof obj === 'object') {
    return Object.entries(obj).flatMap(([k, v]) => leaves(v, prefix ? `${prefix}.${k}` : k));
  }
  return [[prefix, String(obj)]];
}

/** UTF-8 read as Latin-1 / Windows-1252 and written again ("à¤", "Ã©", "â€¦", "Â»"). */
const MOJIBAKE = /Ã.|à¤|à¥|â€|Â[^\w\s]/;

const here = path.dirname(fileURLToPath(import.meta.url));
const localesDir = path.join(here, 'locales');
const backendResources = path.resolve(here, '..', '..', '..', 'backend', 'src', 'main', 'resources');

/** Every locale file of the front-ends (web and mobile share these), found on disk so a new language is covered too. */
const localeFiles = readdirSync(localesDir)
  .filter((name) => name.endsWith('.json'))
  .sort();

/** Every text bundle of the backend (error texts, notification Templates), e.g. notifications_hi.properties. */
const propertyFiles = readdirSync(backendResources)
  .filter((name) => name.endsWith('.properties'))
  .sort();

/**
 * TESTER (F-010 round 3, BUG-3): a text that was saved with the wrong encoding shows as "à¤..." (UTF-8 read as Latin-1 and written
 * again). The key-parity test does not see it. The 14 `emailConfirm` texts of hi and mr were in this state.
 * DEVELOPER (BUG-3 fix): switched on, and widened from en/hi/mr to every locale file and every backend .properties bundle.
 */
describe('text encoding guard', () => {
  it('finds all locale files and backend bundles', () => {
    expect(localeFiles).toEqual(expect.arrayContaining(['en.json', 'hi.json', 'mr.json']));
    expect(propertyFiles).toEqual(
      expect.arrayContaining([
        'messages.properties',
        'messages_hi.properties',
        'messages_mr.properties',
        'notifications.properties',
        'notifications_hi.properties',
        'notifications_mr.properties',
      ]),
    );
  });

  it('the pattern catches the BUG-3 text and passes clean Devanagari', () => {
    expect(MOJIBAKE.test('à¤-à¤®à¥à¤² à¤à¥ à¤ªà¥à¤·à¥à¤à¤¿')).toBe(true);
    expect(MOJIBAKE.test('Sendingâ€¦')).toBe(true);
    expect(MOJIBAKE.test('ई-मेल की पुष्टि')).toBe(false);
    expect(MOJIBAKE.test('ई-मेलची खात्री')).toBe(false);
  });
});

describe.each(localeFiles)('%s: no text with a broken encoding', (name) => {
  it('BUG-3: has no "Ã", "à¤", "à¥" or "â€" mojibake in any key', () => {
    const file: unknown = JSON.parse(readFileSync(path.join(localesDir, name), 'utf8'));
    const all = leaves(file);
    expect(all.length).toBeGreaterThan(100);
    const broken = all.filter(([, text]) => MOJIBAKE.test(text)).map(([key]) => key);
    expect(broken).toEqual([]);
  });
});

describe.each(propertyFiles)('backend %s: no text with a broken encoding', (name) => {
  it('has no mojibake in any line', () => {
    const lines = readFileSync(path.join(backendResources, name), 'utf8').split(/\r?\n/);
    const broken = lines
      .map((line, i) => [i + 1, line] as const)
      .filter(([, line]) => MOJIBAKE.test(line))
      .map(([n, line]) => `${n}: ${line.split('=')[0]}`);
    expect(broken).toEqual([]);
  });
});

describe('Hindi and Marathi e-mail confirmation texts are Devanagari (AC-6.1)', () => {
  it.each(['hi.json', 'mr.json'])('%s emailConfirm', (name) => {
    const file = JSON.parse(readFileSync(path.join(localesDir, name), 'utf8')) as {
      emailConfirm: Record<string, string>;
    };
    const texts = Object.entries(file.emailConfirm);
    expect(texts).toHaveLength(14);
    for (const [key, text] of texts) {
      expect(text, key).toMatch(/[\u0900-\u097F]/);
    }
  });
});
