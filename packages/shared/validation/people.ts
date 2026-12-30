import { z } from './zod';
import { emailAddressSchema } from './email';
import { mobileSchema, nameSchema } from './mobile';
import { COMMITTEE_ROLES, type RoleName } from '../api/people';

// F-003 AC-10.6: a resident is added on the flat; here only the committee roles can be given. The server checks it again.
const roleSchema = z.enum(COMMITTEE_ROLES as [RoleName, ...RoleName[]], { error: 'validation.required' });
const rolesSchema = z.array(roleSchema).min(1, { error: 'validation.rolesRequired' });

/** The invite form (S-6, AC-5.1, 5.3; the address: F-025 AC-6.1). */
export const inviteSchema = z.object({
  name: nameSchema,
  mobile: mobileSchema,
  email: emailAddressSchema,
  roles: rolesSchema,
});
export type InviteFormInput = z.input<typeof inviteSchema>;

/** The edit form of a person (S-7, AC-6.2): the number has its own form (AC-6.6). The resident roles are not part of it. */
export const personSchema = z.object({ name: nameSchema, roles: z.array(roleSchema) });
export type PersonFormInput = z.input<typeof personSchema>;

/** My own profile (S-8, AC-7.2, 7.5): name and language. The login address has its own screen (F-025 S-62). */
export const profileEditSchema = z.object({
  name: nameSchema,
  language: z.enum(['en', 'hi', 'mr'], { error: 'validation.required' }),
});
export type ProfileEditInput = z.input<typeof profileEditSchema>;

/** Another login address for a person (S-7, F-025 AC-9.3): the tick says that the text above it was read. */
export const changePersonEmailSchema = z.object({
  email: emailAddressSchema,
  confirmed: z.literal(true, { error: 'personEmail.confirmRequired' }),
});

/** S-62, step 2: the new address, before a code goes there. */
export const newEmailSchema = z.object({ email: emailAddressSchema });

export const changeMobileSchema = z.object({ mobile: mobileSchema });
