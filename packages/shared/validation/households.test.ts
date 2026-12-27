import { describe, expect, it } from 'vitest';
import {
  endSchema,
  familySchema,
  linkDatesSchema,
  myFamilySchema,
  personEmailPath,
  ownerSchema,
  personChoiceSchema,
  pastDateSchema,
  tenancySchema,
  toChoice,
  transferSchema,
} from './households';

const today = () => '2026-12-13';
const messages = (r: { success: boolean; error?: { issues: { path: PropertyKey[]; message: string }[] } }) =>
  r.success ? [] : r.error!.issues.map((i) => `${i.path.map(String).join('.')}:${i.message}`);

describe('pastDateSchema (design 5.3)', () => {
  const schema = pastDateSchema(today);
  it('takes a date from 1950 to today', () => {
    for (const d of ['1950-01-01', '2020-02-29', '2026-12-13']) expect(schema.safeParse(d).success).toBe(true);
  });
  it('refuses the future, the too old, other shapes and empty', () => {
    expect(messages(schema.safeParse('2026-12-14'))).toEqual([':validation.dateFuture']);
    expect(messages(schema.safeParse('1949-12-31'))).toEqual([':validation.dateOld']);
    expect(schema.safeParse('13-12-2026').success).toBe(false);
    expect(messages(schema.safeParse(''))[0]).toBe(':validation.required');
  });
});

describe('personChoiceSchema', () => {
  it('takes an existing person or a new one, never both and never none', () => {
    expect(personChoiceSchema.safeParse({ memberId: 'abc' }).success).toBe(true);
    expect(
      personChoiceSchema.safeParse({ name: 'Asha Patil', mobile: '98765 43210', email: 'asha@example.in' }).success,
    ).toBe(true);
    expect(messages(personChoiceSchema.safeParse({ memberId: 'abc', email: 'asha@example.in' }))).toEqual([
      ':validation.personChoice',
    ]);
    expect(messages(personChoiceSchema.safeParse({}))).toEqual([':validation.personChoice']);
    expect(
      messages(personChoiceSchema.safeParse({ memberId: 'abc', name: 'Asha Patil', mobile: '9876543210' })),
    ).toEqual([':validation.personChoice']);
  });
  it('checks name, number and address of a new person (F-025 AC-6.2)', () => {
    expect(messages(personChoiceSchema.safeParse({ name: 'A', mobile: '12345' }))).toEqual([
      'name:validation.size',
      'mobile:validation.mobile',
      'email:validation.required',
    ]);
    expect(messages(personChoiceSchema.safeParse({ name: 'Asha Patil', mobile: '9876543210', email: 'asha' }))).toEqual(
      ['email:validation.email'],
    );
  });
});

describe('forms of the households', () => {
  const person = { memberId: 'abc' };
  it('owner: person and date', () => {
    expect(ownerSchema(today).safeParse({ person, ownerSince: '2020-01-01' }).success).toBe(true);
    expect(ownerSchema(today).safeParse({ person, ownerSince: '2027-01-01' }).success).toBe(false);
  });
  it('tenancy: agreement end not before start; "done" needs the date', () => {
    const ok = {
      person,
      movedInOn: '2024-02-01',
      agreementStart: '2024-02-01',
      agreementEnd: '2025-01-31',
      policeVerification: 'NOT_RECORDED',
      policeVerifiedOn: '',
    };
    expect(tenancySchema(today).safeParse(ok).success).toBe(true);
    expect(messages(tenancySchema(today).safeParse({ ...ok, agreementEnd: '2024-01-01' }))).toEqual([
      'agreementEnd:validation.dateOrder',
    ]);
    expect(messages(tenancySchema(today).safeParse({ ...ok, policeVerification: 'DONE' }))).toEqual([
      'policeVerifiedOn:validation.required',
    ]);
  });
  it('family: household and relation are needed; the move-in may be empty', () => {
    const ok = { person, household: 'OWNER', familyRelation: 'SON', movedInOn: '' };
    expect(familySchema(today).safeParse(ok).success).toBe(true);
    expect(familySchema(today).safeParse({ ...ok, familyRelation: '' }).success).toBe(false);
    expect(familySchema(today).safeParse({ ...ok, household: 'NONE' }).success).toBe(false);
  });
  it('my family: always a new person with name, number and address', () => {
    expect(
      myFamilySchema(today).safeParse({
        name: 'Kiran Patil',
        mobile: '9876543210',
        email: 'kiran@example.in',
        familyRelation: 'SPOUSE',
        movedInOn: '',
      }).success,
    ).toBe(true);
    expect(
      myFamilySchema(today).safeParse({
        name: 'Kiran',
        mobile: '9876543210',
        email: '',
        familyRelation: 'SPOUSE',
        movedInOn: '',
      }).success,
    ).toBe(false);
  });
  it('end, transfer and the correction of dates', () => {
    expect(endSchema(today).safeParse({ date: '2026-12-13' }).success).toBe(true);
    expect(transferSchema(today).safeParse({ date: '2026-12-01', newOwners: [] }).success).toBe(false);
    expect(transferSchema(today).safeParse({ date: '2026-12-01', newOwners: [person] }).success).toBe(true);
    expect(linkDatesSchema(today).safeParse({ movedInOn: '2020-01-01', movedOutOn: '' }).success).toBe(true);
    expect(messages(linkDatesSchema(today).safeParse({ movedInOn: '2020-01-01', movedOutOn: '2019-01-01' }))).toEqual([
      'movedOutOn:validation.dateOrder',
    ]);
  });
});

describe('toChoice', () => {
  it('sends an existing person by id, a new person by name and the +91 number', () => {
    expect(toChoice({ memberId: 'm', reactivate: true })).toEqual({ memberId: 'm', reactivate: true });
    expect(toChoice({ memberId: 'm' })).toEqual({ memberId: 'm' });
    expect(toChoice({ name: ' Asha Patil ', mobile: '98765 43210', email: ' asha@example.in ' })).toEqual({
      name: 'Asha Patil',
      mobile: '+919876543210',
      email: 'asha@example.in',
    });
  });
});

describe('personEmailPath (F-025 BR-11)', () => {
  it('finds the form field of an address the server refuses', () => {
    expect(personEmailPath('person.email')).toBe('person.email');
    expect(personEmailPath('tenants[0].email')).toBe('person.email');
    expect(personEmailPath('newOwners[2].email')).toBe('newOwners.2.email');
    for (const other of ['email', 'person.name', 'newOwners[x].email', 'date'])
      expect(personEmailPath(other)).toBeNull();
  });
});
