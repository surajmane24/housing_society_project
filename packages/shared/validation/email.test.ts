import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { emailAddressSchema, maskEmail, normaliseEmail, optionalEmailSchema, parseEmail } from './index';

// The same file as the Java test EmailAddressTest: one set of addresses, the same answers (F-025 AC-6.7, 11.5)
const data = JSON.parse(readFileSync(new URL('../test-fixtures/email-addresses.json', import.meta.url), 'utf8')) as {
  valid: Array<{ input: string; normalised: string; masked: string }>;
  invalid: string[];
};
const messageOf = (r: { success: boolean; error?: { issues: { message: string }[] } }) =>
  r.error?.issues.map((i) => i.message);

describe('parseEmail (shared test data with the backend)', () => {
  it.each(data.valid)('accepts $input', ({ input, normalised, masked }) => {
    const parsed = parseEmail(input);
    expect(parsed).toBe(input.trim());
    expect(normaliseEmail(input)).toBe(normalised);
    expect(maskEmail(parsed!)).toBe(masked);
    expect(emailAddressSchema.parse(input)).toBe(input.trim());
  });
  it.each(data.invalid)('refuses %j', (input) => {
    expect(parseEmail(input)).toBeNull();
    expect(emailAddressSchema.safeParse(input).success).toBe(false);
  });
});

describe('schemas', () => {
  it('a required address: one message, a translation key', () => {
    expect(messageOf(emailAddressSchema.safeParse('  '))).toEqual(['validation.required']);
    expect(messageOf(emailAddressSchema.safeParse('asha'))).toEqual(['validation.email']);
  });
  it('an optional address may be empty', () => {
    expect(optionalEmailSchema.parse(' ')).toBe('');
    expect(messageOf(optionalEmailSchema.safeParse('asha@'))).toEqual(['validation.email']);
  });
  it('masks what is no address at all', () => {
    expect(maskEmail('x')).toBe('***');
    expect(maskEmail('@example.in')).toBe('***');
  });
});
