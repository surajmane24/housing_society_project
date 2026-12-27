import { describe, expect, it } from 'vitest';
import { changeMobileSchema, inviteSchema, personSchema, profileEditSchema } from './people';

const base = { name: 'Asha Patil', mobile: '98765 43210', email: ' asha@example.in ', roles: ['TREASURER'] as const };
const messages = (r: { success: boolean; error?: { issues: { path: PropertyKey[]; message: string }[] } }) =>
  r.success ? [] : r.error!.issues.map((i) => `${String(i.path[0])}:${i.message}`);

describe('inviteSchema (AC-5.1 to 5.3)', () => {
  it('accepts a valid invitation and trims the text', () => {
    const r = inviteSchema.safeParse({ ...base, name: '  Asha Patil ' });
    expect(r.success && r.data).toMatchObject({ name: 'Asha Patil', email: 'asha@example.in' });
  });
  it('takes committee roles only: residents are added on the flat (F-003 AC-10.6)', () => {
    for (const role of ['OWNER', 'TENANT', 'FAMILY_MEMBER']) {
      expect(inviteSchema.safeParse({ ...base, roles: [role] }).success).toBe(false);
    }
    expect(inviteSchema.safeParse({ ...base, roles: ['SOCIETY_ADMIN', 'TREASURER', 'COMMITTEE_MEMBER'] }).success).toBe(
      true,
    );
    expect(inviteSchema.safeParse({ ...base, roles: ['TREASURER', 'TENANT'] }).success).toBe(false);
  });
  it('needs one e-mail address of the usual format (F-025 AC-6.1, 6.7)', () => {
    expect(messages(inviteSchema.safeParse({ ...base, email: '' }))).toEqual(['email:validation.required']);
    for (const email of ['asha', 'a@example.in, b@example.in', 'off\u200Bice@example.in']) {
      expect(messages(inviteSchema.safeParse({ ...base, email }))).toEqual(['email:validation.email']);
    }
  });
  it('needs a committee role, a name of 2 to 100 characters and a valid number', () => {
    expect(messages(inviteSchema.safeParse({ ...base, roles: [] }))).toEqual(['roles:validation.rolesRequired']);
    expect(inviteSchema.safeParse({ ...base, roles: ['SUPER_ADMIN'] }).success).toBe(false);
    expect(inviteSchema.safeParse({ ...base, roles: ['SECURITY_GUARD'] }).success).toBe(false);
    expect(messages(inviteSchema.safeParse({ ...base, name: 'A' }))).toEqual(['name:validation.nameLength']);
    expect(messages(inviteSchema.safeParse({ ...base, mobile: '12345' }))).toEqual(['mobile:validation.mobile']);
  });
});

describe('other schemas', () => {
  it('personSchema takes the committee roles, may leave them empty (resident roles stay) and has no number or flat', () => {
    expect(personSchema.safeParse({ name: 'Asha', roles: ['TREASURER'] }).success).toBe(true);
    expect(personSchema.safeParse({ name: 'Asha', roles: [] }).success).toBe(true);
    expect(personSchema.safeParse({ name: 'Asha', roles: ['OWNER'] }).success).toBe(false);
  });
  it('profileEditSchema takes an empty or valid email only (AC-7.5)', () => {
    expect(profileEditSchema.safeParse({ name: 'Asha', email: '', language: 'hi' }).success).toBe(true);
    expect(profileEditSchema.safeParse({ name: 'Asha', email: 'a@b.in', language: 'en' }).success).toBe(true);
    expect(messages(profileEditSchema.safeParse({ name: 'Asha', email: 'nope', language: 'en' }))).toEqual([
      'email:validation.email',
    ]);
    expect(messages(profileEditSchema.safeParse({ name: '', email: '', language: 'en' }))[0]).toBe(
      'name:validation.required',
    );
  });
  it('profileEditSchema refuses hidden and direction characters in the email (F-003/SEC-1)', () => {
    for (const email of ['off\u202Eice@a.in', 'off\u200Bice@a.in', 'off\u0085ice@a.in']) {
      expect(profileEditSchema.safeParse({ name: 'Asha', email, language: 'en' }).success).toBe(false);
    }
  });
  it('changeMobileSchema checks the number', () => {
    expect(changeMobileSchema.safeParse({ mobile: '+91 98765 43210' }).success).toBe(true);
    expect(changeMobileSchema.safeParse({ mobile: '0' }).success).toBe(false);
  });
});
