import { z } from './zod';
import { emailAddressSchema } from './email';
import { mobileSchema, nameSchema, normalizeMobile } from './mobile';
import { FAMILY_RELATIONS, POLICE_VERIFICATIONS, type PersonChoice } from '../api/households';
import { todayIst } from '../format/date';

/** The earliest date the server accepts (design 5.3): before 1950 is a typing mistake. */
export const EARLIEST_DATE = '1950-01-01';

/**
 * A business date `yyyy-mm-dd`, from 1950 to today in IST. Same rule as the backend `pastDate`; the server checks again.
 * `today` can be given for a test.
 */
export function pastDateSchema(today: () => string = () => todayIst()) {
  return z
    .string()
    .trim()
    .min(1, { error: 'validation.required' })
    .regex(/^\d{4}-\d{2}-\d{2}$/, { error: 'validation.invalid' })
    .refine((v) => v >= EARLIEST_DATE, { error: 'validation.dateOld' })
    .refine((v) => v <= today(), { error: 'validation.dateFuture' });
}

const optionalDate = (today: () => string) => z.union([z.literal(''), pastDateSchema(today)]);
const anyOptionalDate = z.union([
  z.literal(''),
  z.string().regex(/^\d{4}-\d{2}-\d{2}$/, { error: 'validation.invalid' }),
]);

/**
 * The person of a link: one who is in HSP already (chosen from the list), or a new one by name, number and e-mail address (design 3.4;
 * F-025 AC-6.2).
 */
export const personChoiceSchema = z
  .object({ memberId: z.string(), name: z.string(), mobile: z.string(), email: z.string(), reactivate: z.boolean() })
  .partial()
  .superRefine((v, ctx) => {
    const existing = !!v.memberId;
    const fresh = !!v.name?.trim() || !!v.mobile?.trim() || !!v.email?.trim();
    if (existing === fresh) {
      ctx.addIssue({ code: 'custom', message: 'validation.personChoice' });
      return;
    }
    if (fresh) {
      if (!nameSchema.safeParse(v.name ?? '').success) {
        ctx.addIssue({ code: 'custom', path: ['name'], message: 'validation.size' });
      }
      if (!mobileSchema.safeParse(v.mobile ?? '').success) {
        ctx.addIssue({ code: 'custom', path: ['mobile'], message: 'validation.mobile' });
      }
      const email = emailAddressSchema.safeParse(v.email ?? '');
      if (!email.success) {
        ctx.addIssue({ code: 'custom', path: ['email'], message: email.error.issues[0]!.message });
      }
    }
  });
export type PersonChoiceInput = z.input<typeof personChoiceSchema>;

/** AC-5.1: an owner joins the flat on a date. */
export function ownerSchema(today: () => string = () => todayIst()) {
  return z.object({ person: personChoiceSchema, ownerSince: pastDateSchema(today), primary: z.boolean().optional() });
}

/** AC-6.1: tenants move in; the agreement and the police verification may follow later (AC-6.4). */
export function tenancySchema(today: () => string = () => todayIst()) {
  return z
    .object({
      person: personChoiceSchema,
      movedInOn: pastDateSchema(today),
      agreementStart: anyOptionalDate,
      agreementEnd: anyOptionalDate,
      policeVerification: z.enum(POLICE_VERIFICATIONS as [string, ...string[]]),
      policeVerifiedOn: optionalDate(today),
    })
    .superRefine((v, ctx) => {
      if (v.agreementStart && v.agreementEnd && v.agreementEnd < v.agreementStart) {
        ctx.addIssue({ code: 'custom', path: ['agreementEnd'], message: 'validation.dateOrder' });
      }
      if (v.policeVerification === 'DONE' && !v.policeVerifiedOn) {
        ctx.addIssue({ code: 'custom', path: ['policeVerifiedOn'], message: 'validation.required' });
      }
    });
}

/** A co-tenant joins the current tenancy (AC-6.2). */
export function coTenantSchema(today: () => string = () => todayIst()) {
  return z.object({ person: personChoiceSchema, movedInOn: pastDateSchema(today) });
}

/** AC-7.8: a family member of a household, with the relation. */
export function familySchema(today: () => string = () => todayIst()) {
  return z.object({
    person: personChoiceSchema,
    household: z.enum(['OWNER', 'TENANT']),
    familyRelation: z.enum(FAMILY_RELATIONS as [string, ...string[]], { error: 'validation.required' }),
    movedInOn: optionalDate(today),
  });
}

/** A resident adds a family member to his own household (AC-7.1): always a new person by name, number and e-mail address (F-025 AC-6.3). */
export function myFamilySchema(today: () => string = () => todayIst()) {
  return z.object({
    name: nameSchema,
    mobile: mobileSchema,
    email: emailAddressSchema,
    familyRelation: z.enum(FAMILY_RELATIONS as [string, ...string[]], { error: 'validation.required' }),
    movedInOn: optionalDate(today),
  });
}

/** Ending a link, a household or a tenancy: one date, on or after the move-in (the server knows the move-in and checks it). */
export function endSchema(today: () => string = () => todayIst()) {
  return z.object({ date: pastDateSchema(today) });
}

/** A transfer: the date and at least one new owner (design 3.4). */
export function transferSchema(today: () => string = () => todayIst()) {
  return z.object({
    date: pastDateSchema(today),
    newOwners: z.array(personChoiceSchema).min(1, { error: 'validation.required' }),
  });
}

/** AC-8.2: correct the dates of a link; the move-out is empty for a current link and not before the move-in. */
export function linkDatesSchema(today: () => string = () => todayIst()) {
  return z.object({ movedInOn: pastDateSchema(today), movedOutOn: optionalDate(today) }).superRefine((v, ctx) => {
    if (v.movedOutOn && v.movedOutOn < v.movedInOn) {
      ctx.addIssue({ code: 'custom', path: ['movedOutOn'], message: 'validation.dateOrder' });
    }
  });
}

/** The person of a form as the API wants it: an existing member, or name, normalised number and address; empty parts are left out. */
export function toChoice(value: PersonChoiceInput): PersonChoice {
  if (value.memberId) return { memberId: value.memberId, ...(value.reactivate ? { reactivate: true } : {}) };
  const mobile = value.mobile?.trim() ?? '';
  return {
    name: value.name?.trim() ?? '',
    mobile: normalizeMobile(mobile) ?? mobile,
    email: value.email?.trim() ?? '',
  };
}

/**
 * Where the form shows an address that the server refuses for the new person of a link (the sharing rules, F-025 BR-11): the server names the place in
 * the request (`person.email`, `tenants[0].email`, `newOwners[1].email`), and the tenancy form has its one tenant as `person`. Null: another field.
 */
export function personEmailPath(field: string): 'person.email' | `newOwners.${number}.email` | null {
  if (field === 'person.email' || field === 'tenants[0].email') return 'person.email';
  const owner = /^newOwners\[(\d+)\]\.email$/.exec(field);
  return owner ? `newOwners.${Number(owner[1])}.email` : null;
}
