import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { codeSchema, maskMobile, mobileSchema, normalizeMobile, profileSchema } from './index';

// The same file as the Java test MobileNumberTest: one set of numbers, the same answers (AC-1.3)
const data = JSON.parse(readFileSync(new URL('../test-fixtures/mobile-numbers.json', import.meta.url), 'utf8')) as {
  valid: Array<{ input: string; e164: string; masked: string }>;
  invalid: string[];
};

describe('normalizeMobile (shared test data with the backend)', () => {
  it.each(data.valid)('accepts $input', ({ input, e164, masked }) => {
    expect(normalizeMobile(input)).toBe(e164);
    expect(maskMobile(e164)).toBe(masked);
  });
  it.each(data.invalid)('refuses %j', (input) => {
    expect(normalizeMobile(input)).toBeNull();
  });
});

describe('schemas', () => {
  it('mobileSchema gives translation keys as messages', () => {
    expect(mobileSchema.safeParse('9876543210').success).toBe(true);
    const bad = mobileSchema.safeParse('12345');
    expect(bad.success ? '' : bad.error.issues[0]?.message).toBe('validation.mobile');
    const empty = mobileSchema.safeParse('  ');
    expect(empty.success ? '' : empty.error.issues[0]?.message).toBe('validation.required');
  });

  it('codeSchema wants 6 digits', () => {
    expect(codeSchema.safeParse('123456').success).toBe(true);
    for (const v of ['12345', '1234567', 'abcdef', '12 456']) expect(codeSchema.safeParse(v).success).toBe(false);
  });

  it('profileSchema trims the name and checks the length and the language', () => {
    const ok = profileSchema.safeParse({ name: '  Asha Patil ', language: 'mr' });
    expect(ok.success && ok.data.name).toBe('Asha Patil');
    expect(profileSchema.safeParse({ name: ' A ', language: 'en' }).success).toBe(false);
    expect(profileSchema.safeParse({ name: 'x'.repeat(101), language: 'en' }).success).toBe(false);
    expect(profileSchema.safeParse({ name: 'Asha', language: 'fr' }).success).toBe(false);
  });

  it('does not try new Function (jitless, AC-8.1)', () => {
    const original = globalThis.Function;
    let called = false;
    globalThis.Function = new Proxy(original, {
      construct(target, args) {
        called = true;
        return Reflect.construct(target, args);
      },
    });
    try {
      profileSchema.safeParse({ name: 'Asha', language: 'en' });
    } finally {
      globalThis.Function = original;
    }
    expect(called).toBe(false);
  });
});
