import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { formatDateOnly } from './date';
import { formatInr } from './money';

// F-010 T-A4: the same file as the Java test FormatCasesTest, so a message shows the amount and the date as the screen does
const data = JSON.parse(readFileSync(new URL('../test-fixtures/format-cases.json', import.meta.url), 'utf8')) as {
  inr: Array<{ input: string; expected: string }>;
  dateOnly: Array<{ input: string; expected: string }>;
};

describe('shared format cases (server messages and screens agree)', () => {
  it.each(data.inr)('amount $input -> $expected', ({ input, expected }) => {
    expect(formatInr(input)).toBe(expected);
  });
  it.each(data.dateOnly)('date $input -> $expected', ({ input, expected }) => {
    expect(formatDateOnly(input)).toBe(expected);
  });
});
