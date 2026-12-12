import { z } from './zod';
import { mobileSchema, nameSchema } from './mobile';
import { isSafeText, startsWithLetterOrDigit } from './text';
import { COMMITTEE_ROLES, type RoleName } from '../api/people';

// F-003 AC-10.6: a resident is added on the flat; here only the committee roles can be given. The server checks it again.
const roleSchema = z.enum(COMMITTEE_ROLES as [RoleName, ...RoleName[]], { error: 'validation.required' });
const rolesSchema = z.array(roleSchema).min(1, { error: 'validation.rolesRequired' });

/** The invite form (S-6, AC-5.1, 5.3). */
export const inviteSchema = z.object({ name: nameSchema, mobile: mobileSchema, roles: rolesSchema });
export type InviteFormInput = z.input<typeof inviteSchema>;

/** The edit form of a person (S-7, AC-6.2): the number has its own form (AC-6.6). The resident roles are not part of it. */
export const personSchema = z.object({ name: nameSchema, roles: z.array(roleSchema) });
export type PersonFormInput = z.input<typeof personSchema>;

/** My own profile (S-8, AC-7.2, 7.5): name, email (may be empty) and language. */
export const profileEditSchema = z.object({
  name: nameSchema,
  email: z
    .string()
    .trim()
    .max(254, { error: 'validation.email' })
    .refine(isSafeText, { error: 'validation.email' })
    .refine((v) => v === '' || /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v), {
      error: 'validation.email',
    }),
  language: z.enum(['en', 'hi', 'mr'], { error: 'validation.required' }),
});
export type ProfileEditInput = z.input<typeof profileEditSchema>;

export const changeMobileSchema = z.object({ mobile: mobileSchema });
