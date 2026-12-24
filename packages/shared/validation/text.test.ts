import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { nameSchema } from './mobile';
import { isSafeText, normaliseLineBreaks, startsWithLetterOrDigit, stripSpaces, textLength } from './text';

// The same file as the Java test TextRulesTest: one set of texts, the same answers (O-S1, AC-1.10)
const data = JSON.parse(readFileSync(new URL('../test-fixtures/safe-text.json', import.meta.url), 'utf8')) as {
  safe: Array<{ input: string; note: string }>;
  unsafe: Array<{ input: string; note: string }>;
  startsWithLetterOrDigit: { yes: string[]; no: string[] };
  allowLineBreaks: { safe: string[]; unsafe: string[] };
};

describe('isSafeText (shared test data with the backend)', () => {
  it.each(data.safe)('accepts: $note', ({ input }) => {
    expect(isSafeText(input)).toBe(true);
  });
  it.each(data.unsafe)('refuses: $note', ({ input }) => {
    expect(isSafeText(input)).toBe(false);
  });
});

describe('isSafeText with allowLineBreaks (D-20)', () => {
  it.each(data.allowLineBreaks.safe)('accepts %j', (input) => {
    expect(isSafeText(input, { allowLineBreaks: true })).toBe(true);
  });
  it.each(data.allowLineBreaks.unsafe)('refuses %j', (input) => {
    expect(isSafeText(input, { allowLineBreaks: true })).toBe(false);
  });
  it('refuses a line break without the option', () => {
    expect(isSafeText('A\nB')).toBe(false);
    expect(isSafeText('A\r\nB')).toBe(false);
  });
});

describe('startsWithLetterOrDigit (shared test data with the backend)', () => {
  it.each(data.startsWithLetterOrDigit.yes)('accepts %j', (input) => {
    expect(startsWithLetterOrDigit(input)).toBe(true);
  });
  it.each(data.startsWithLetterOrDigit.no)('refuses %j', (input) => {
    expect(startsWithLetterOrDigit(input)).toBe(false);
  });
});

describe('nameSchema with the text rules', () => {
  it('gives the key validation.text for a hidden character and for a name that does not start with a letter or digit', () => {
    for (const bad of ['Asha​Patil', 'Asha\u0000Patil', '=SUM(A1)', '@home']) {
      const result = nameSchema.safeParse(bad);
      expect(result.success ? '' : result.error.issues.map((i) => i.message)).toContain('validation.text');
    }
    expect(nameSchema.safeParse('आशा पाटील').success).toBe(true);
    expect(nameSchema.safeParse('  Asha Patil ').success).toBe(true);
  });
});

describe('spaces, length and line breaks (F-008 trap 12, shared test data with the backend)', () => {
  const spaces = JSON.parse(readFileSync(new URL('../test-fixtures/text-spaces.json', import.meta.url), 'utf8')) as {
    spaces: string[];
    notSpaces: string[];
    strip: { input: string; output: string; note: string }[];
    length: { input: string; length: number }[];
    lines: { input: string; output: string }[];
  };
  const char = (name: string) => String.fromCodePoint(parseInt(name.slice(2), 16));

  it.each(spaces.spaces)('%s is a space', (name) => {
    const s = char(name);
    expect(stripSpaces(`${s}${s}a${s}b${s}`)).toBe(`a${s}b`);
    expect(stripSpaces(s)).toBe('');
  });
  it.each(spaces.notSpaces)('%s is no space', (name) => {
    expect(stripSpaces(`${char(name)}x${char(name)}`)).toBe(`${char(name)}x${char(name)}`);
  });
  it.each(spaces.strip)('strips: $note', ({ input, output }) => {
    expect(stripSpaces(input)).toBe(output);
  });
  it.each(spaces.length)('counts %j', ({ input, length }) => {
    expect(textLength(input)).toBe(length);
  });
  it.each(spaces.lines)('line breaks of %j', ({ input, output }) => {
    expect(normaliseLineBreaks(input)).toBe(output);
  });
});
