import { z } from './zod';
import { mobileSchema, nameSchema } from './mobile';
import { isSafeText, startsWithLetterOrDigit } from './text';
import { RESIDENT_ROLES, ROLES, type RoleName } from '../api/people';

const roleSchema = z.enum(ROLES, { error: 'validation.required' });
const rolesSchema = z.array(roleSchema).min(1, { error: 'validation.rolesRequired' });
const flatLabelSchema = z
  .string()
  .trim()
  .max(30, { error: 'validation.flatLength' })
  .refine(isSafeText, { error: 'validation.text' })
  .refine((v) => v === '' || startsWithLetterOrDigit(v), { error: 'validation.text' });

/** AC-5.2: a resident role needs a flat label; for committee roles alone it is optional. Same rule as the backend. */
export function needsFlatLabel(roles: readonly RoleName[]): boolean {
  return roles.some((r) => RESIDENT_ROLES.includes(r));
}

const withFlatRule = <T extends { roles: RoleName[]; flatLabel: string }>(value: T, ctx: z.core.$RefinementCtx<T>) => {
  if (needsFlatLabel(value.roles) && value.flatLabel.trim() === '') {
    ctx.addIssue({ code: 'custom', path: ['flatLabel'], message: 'validation.flatRequired' });
  }
};

/** The invite form (S-6, AC-5.1 to 5.3). */
export const inviteSchema = z
  .object({ name: nameSchema, mobile: mobileSchema, roles: rolesSchema, flatLabel: flatLabelSchema })
  .superRefine(withFlatRule);
export type InviteFormInput = z.input<typeof inviteSchema>;

/** The edit form of a person (S-7, AC-6.2): the number has its own form (AC-6.6). */
export const personSchema = z
  .object({ name: nameSchema, roles: rolesSchema, flatLabel: flatLabelSchema })
  .superRefine(withFlatRule);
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
