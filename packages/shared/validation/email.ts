import { z } from './zod';

export const EMAIL_MAX_LENGTH = 254;

const ATOM = "[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+";
const LABEL = '[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?';
const FORMAT = new RegExp(
  `^(?=[^@]{1,64}@)${ATOM}(?:\\.${ATOM})*@(?:${LABEL}\\.)+[A-Za-z][A-Za-z0-9-]{0,61}[A-Za-z0-9]$`,
);

const withoutSpacesAround = (text: string): string => text.replace(/^ +/, '').replace(/ +$/, '');

/**
 * One e-mail address (F-025 AC-6.7): at most 254 characters, the usual format, ASCII only, so no hidden character and no space. Plain spaces
 * around it are removed. Returns the address as typed, or null. Same rules as the backend `EmailAddress`, same test data
 * (`test-fixtures/email-addresses.json`).
 */
export function parseEmail(input: string): string | null {
  const s = withoutSpacesAround(input);
  return s.length <= EMAIL_MAX_LENGTH && FORMAT.test(s) ? s : null;
}

/** The form for comparing two addresses (AC-11.5): upper and lower case and spaces around them do not matter, nothing else is equal. */
export const normaliseEmail = (address: string): string => withoutSpacesAround(address).toLowerCase();

/** `a***@example.in`: the first character and the domain (AC-14.4). */
export function maskEmail(address: string): string {
  const at = address.lastIndexOf('@');
  if (at < 1) return '***';
  return `${String.fromCodePoint(address.codePointAt(0)!)}***${address.slice(at)}`;
}

/** An address that may be empty. The result has no spaces around it. */
export const optionalEmailSchema = z
  .string()
  .transform(withoutSpacesAround)
  .refine((v) => v === '' || parseEmail(v) !== null, { error: 'validation.email' });

/** A required address (AC-6.1). */
export const emailAddressSchema = z
  .string()
  .transform(withoutSpacesAround)
  .refine((v) => v !== '', { error: 'validation.required', abort: true })
  .refine((v) => parseEmail(v) !== null, { error: 'validation.email' });
