import { z } from './zod';
import { isSafeText, startsWithLetterOrDigit } from './text';
import { FLAT_TYPES, FLAT_USES, AREA_BASES, INDIAN_STATES } from '../api/structure';

const safe = (s: z.ZodString) =>
  s.refine(isSafeText, { error: 'validation.text' }).refine((v) => v === '' || startsWithLetterOrDigit(v), {
    error: 'validation.text',
  });
const optionalText = (max: number) => safe(z.string().trim().max(max, { error: 'validation.size' }));

/** Wing code: 1 to 10 letters or digits (AC-3.1). Same rule as the backend `WingCreate`. */
export const wingSchema = z.object({
  code: z
    .string()
    .trim()
    .min(1, { error: 'validation.required' })
    .regex(/^[A-Za-z0-9]{1,10}$/, { error: 'validation.wingCode' }),
  name: optionalText(50),
});
export type WingFormInput = z.input<typeof wingSchema>;

/** AC-4.3: square feet, more than 0, at most 99999.99, at most 2 decimals. */
export const areaSchema = z
  .string()
  .trim()
  .min(1, { error: 'validation.required' })
  .regex(/^\d{1,5}(\.\d{1,2})?$/, { error: 'validation.area' })
  .refine((v) => Number(v) > 0, { error: 'validation.area' });

/** The flat form (S-12, AC-4.1 to 4.3). The number may hold letters, digits, `/` and `-` inside, never a space (E-19). */
export const flatSchema = z.object({
  wingId: z.string().min(1, { error: 'validation.required' }),
  number: z
    .string()
    .trim()
    .min(1, { error: 'validation.required' })
    .regex(/^[A-Za-z0-9][A-Za-z0-9/-]{0,9}$/, { error: 'validation.flatNumber' }),
  floor: z
    .string()
    .trim()
    .min(1, { error: 'validation.required' })
    .regex(/^-?\d{1,3}$/, { error: 'validation.floor' })
    .refine((v) => Number(v) >= -3 && Number(v) <= 200, { error: 'validation.floor' }),
  type: z.enum(FLAT_TYPES as [string, ...string[]], { error: 'validation.required' }),
  use: z.enum(FLAT_USES as [string, ...string[]], { error: 'validation.required' }),
  area: areaSchema,
  shareCertificateNo: optionalText(30),
  ownerLivesHere: z.boolean(),
});
export type FlatFormInput = z.input<typeof flatSchema>;

/** The text of a phone is accepted when ten digits remain after the prefix `+91`, `91` or `0` (backend `IndianPhone`). */
export function isIndianPhone(input: string): boolean {
  let s = input.replace(/[\s()-]/g, '');
  if (s.startsWith('+91')) s = s.slice(3);
  else if (s.length === 12 && s.startsWith('91')) s = s.slice(2);
  else if (s.length === 11 && s.startsWith('0')) s = s.slice(1);
  return /^[1-9]\d{9}$/.test(s);
}

/** The society profile form (S-10, AC-2.1). PAN and GSTIN are upper-cased by the server, so either case is fine here. */
export const societySchema = z.object({
  name: safe(z.string().trim().min(2, { error: 'validation.nameLength' }).max(150, { error: 'validation.size' })),
  registrationNo: optionalText(50),
  registrationDate: z
    .string()
    .trim()
    .refine((v) => v === '' || /^\d{4}-\d{2}-\d{2}$/.test(v), { error: 'validation.invalid' }),
  addressLine1: safe(z.string().trim().min(1, { error: 'validation.required' }).max(150, { error: 'validation.size' })),
  addressLine2: optionalText(150),
  locality: optionalText(150),
  city: safe(z.string().trim().min(1, { error: 'validation.required' }).max(80, { error: 'validation.size' })),
  stateCode: z.enum(INDIAN_STATES.map((s) => s.code) as [string, ...string[]], { error: 'validation.required' }),
  pinCode: z
    .string()
    .trim()
    .min(1, { error: 'validation.required' })
    .regex(/^[1-9][0-9]{5}$/, { error: 'validation.pin' }),
  email: z
    .string()
    .trim()
    .max(254, { error: 'validation.size' })
    .refine(isSafeText, { error: 'validation.text' })
    .refine((v) => v === '' || /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v), { error: 'validation.email' }),
  phone: z
    .string()
    .trim()
    .refine((v) => v === '' || isIndianPhone(v), { error: 'validation.phone' }),
  pan: z
    .string()
    .trim()
    .refine((v) => v === '' || /^[A-Za-z]{5}[0-9]{4}[A-Za-z]$/.test(v), { error: 'validation.pan' }),
  gstin: z
    .string()
    .trim()
    .refine((v) => v === '' || /^[0-9]{2}[A-Za-z]{5}[0-9]{4}[A-Za-z][1-9A-Za-z][Zz][0-9A-Za-z]$/.test(v), {
      error: 'validation.gstin',
    }),
  areaBasis: z.enum(AREA_BASES as [string, ...string[]], { error: 'validation.required' }),
});
export type SocietyFormInput = z.input<typeof societySchema>;
