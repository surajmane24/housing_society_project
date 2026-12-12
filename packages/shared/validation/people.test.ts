import { describe, expect, it } from 'vitest';
import { changeMobileSchema, inviteSchema, needsFlatLabel, personSchema, profileEditSchema } from './people';

const base = { name: 'Asha Patil', mobile: '98765 43210', roles: ['OWNER'] as const, flatLabel: 'A-302' };
const messages = (r: { success: boolean; error?: { issues: { path: PropertyKey[]; message: string }[] } }) =>
  r.success ? [] : r.error!.issues.map((i) => `${String(i.path[0])}:${i.message}`);

describe('inviteSchema (AC-5.1 to 5.3)', () => {
  it('accepts a valid invitation and trims the text', () => {
    const r = inviteSchema.safeParse({ ...base, name: '  Asha Patil ', flatLabel: ' A-302 ' });
    expect(r.success && r.data).toMatchObject({ name: 'Asha Patil', flatLabel: 'A-302' });
  });
  it('needs a flat for resident roles and not for committee roles alone', () => {
    expect(messages(inviteSchema.safeParse({ ...base, flatLabel: '  ' }))).toEqual([
      'flatLabel:validation.flatRequired',
    ]);
    expect(inviteSchema.safeParse({ ...base, roles: ['TREASURER', 'COMMITTEE_MEMBER'], flatLabel: '' }).success).toBe(
      true,
    );
    expect(messages(inviteSchema.safeParse({ ...base, roles: ['TREASURER', 'TENANT'], flatLabel: '' }))).toEqual([
      'flatLabel:validation.flatRequired',
    ]);
  });
  it('needs a role from the six, a name of 2 to 100 characters and a valid number', () => {
    expect(messages(inviteSchema.safeParse({ ...base, roles: [] }))).toEqual(['roles:validation.rolesRequired']);
    expect(inviteSchema.safeParse({ ...base, roles: ['SUPER_ADMIN'] }).success).toBe(false);
    expect(inviteSchema.safeParse({ ...base, roles: ['SECURITY_GUARD'] }).success).toBe(false);
    expect(messages(inviteSchema.safeParse({ ...base, name: 'A' }))).toEqual(['name:validation.nameLength']);
    expect(messages(inviteSchema.safeParse({ ...base, mobile: '12345' }))).toEqual(['mobile:validation.mobile']);
    expect(messages(inviteSchema.safeParse({ ...base, flatLabel: 'x'.repeat(31) }))).toContain(
      'flatLabel:validation.flatLength',
    );
  });
});

describe('other schemas', () => {
  it('personSchema has the same role and flat rule and no number', () => {
    expect(personSchema.safeParse({ name: 'Asha', roles: ['OWNER'], flatLabel: 'B-1' }).success).toBe(true);
    expect(personSchema.safeParse({ name: 'Asha', roles: ['OWNER'], flatLabel: '' }).success).toBe(false);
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
  it('needsFlatLabel is true for each resident role only', () => {
    expect(needsFlatLabel(['OWNER'])).toBe(true);
    expect(needsFlatLabel(['FAMILY_MEMBER'])).toBe(true);
    expect(needsFlatLabel(['SOCIETY_ADMIN', 'TREASURER'])).toBe(false);
  });
});
