import { z } from './zod';
import { isSafeText, startsWithLetterOrDigit } from './text';

/**
 * Indian mobile number in any accepted notation (AC-1.3). Same rules as the backend `MobileNumber`, same test data
 * (`test-fixtures/mobile-numbers.json`): spaces and `-` are removed, then `+91`, a leading `91` (12 digits) or a
 * leading `0` (11 digits) is cut, and ten digits `[6-9][0-9]{9}` must remain. Returns `+91…` or null.
 */
export function normalizeMobile(input: string): string | null {
  let s = input.replaceAll(' ', '').replaceAll('-', '');
  if (s.startsWith('+91')) s = s.slice(3);
  else if (s.length === 12 && s.startsWith('91')) s = s.slice(2);
  else if (s.length === 11 && s.startsWith('0')) s = s.slice(1);
  return /^[6-9][0-9]{9}$/.test(s) ? `+91${s}` : null;
}

/** `+91 ******3210` for a normalised number. */
export function maskMobile(e164: string): string {
  return `+91 ******${e164.slice(-4)}`;
}

/** Messages are translation keys, so the form shows the text in the language of the person (AC-8.8). */
export const mobileSchema = z
  .string()
  .trim()
  .min(1, { error: 'validation.required' })
  .refine((v) => normalizeMobile(v) !== null, { error: 'validation.mobile' });

export const codeSchema = z
  .string()
  .trim()
  .min(1, { error: 'validation.required' })
  .regex(/^[0-9]{6}$/, { error: 'validation.code' });

export const nameSchema = z
  .string()
  .trim()
  .min(1, { error: 'validation.required' })
  .min(2, { error: 'validation.nameLength' })
  .max(100, { error: 'validation.nameLength' })
  .refine(isSafeText, { error: 'validation.text' })
  .refine((v) => v === '' || startsWithLetterOrDigit(v), { error: 'validation.text' });

export const languageSchema = z.enum(['en', 'hi', 'mr'], { error: 'validation.required' });

/** The welcome step (AC-5.6) and, later, the profile form (AC-7.5): name and language. */
export const profileSchema = z.object({ name: nameSchema, language: languageSchema });
export type ProfileInput = z.input<typeof profileSchema>;
