import { describe, expect, it } from 'vitest';
import { areaSchema, flatSchema, isIndianPhone, societySchema, wingSchema } from './structure';
import { defaultUseFor, FLAT_TYPES, INDIAN_STATES } from '../api/structure';

const flat = {
  wingId: 'w1',
  number: 'A-302',
  floor: '3',
  type: 'TWO_BHK',
  use: 'RESIDENTIAL',
  area: '850.50',
  shareCertificateNo: '',
  ownerLivesHere: true,
};
const society = {
  name: 'Green Meadows Society',
  registrationNo: '',
  registrationDate: '',
  addressLine1: '12 Lake Road',
  addressLine2: '',
  locality: '',
  city: 'Pune',
  stateCode: 'MH',
  pinCode: '411001',
  email: '',
  phone: '',
  pan: '',
  gstin: '',
  areaBasis: 'CARPET',
};
const fields = (r: { success: boolean; error?: { issues: { path: PropertyKey[] }[] } }) =>
  r.success ? [] : [...new Set(r.error!.issues.map((i) => String(i.path[0])))];

describe('wingSchema (AC-3.1)', () => {
  it.each(['A', 'b2', 'ABCDEFGHIJ', ' A '])('accepts %j', (code) => {
    expect(wingSchema.safeParse({ code, name: '' }).success).toBe(true);
  });
  it.each(['', '   ', 'A B', 'A-1', 'ABCDEFGHIJK', 'A/1', 'अ'])('refuses %j', (code) => {
    expect(fields(wingSchema.safeParse({ code, name: '' }))).toEqual(['code']);
  });
  it('refuses a name that starts with a formula character', () => {
    expect(fields(wingSchema.safeParse({ code: 'A', name: '=cmd' }))).toEqual(['name']);
  });
});

describe('areaSchema (AC-4.3)', () => {
  it.each(['0.01', '1', '99999.99', '850.5', ' 850.25 '])('accepts %j', (v) => {
    expect(areaSchema.safeParse(v).success).toBe(true);
  });
  it.each(['', '0', '0.00', '-5', '100000', '850.255', 'abc', '1e3', '1,000'])('refuses %j', (v) => {
    expect(areaSchema.safeParse(v).success).toBe(false);
  });
});

describe('flatSchema (AC-4.1, 4.2, E-19)', () => {
  it('accepts a valid flat', () => expect(flatSchema.safeParse(flat).success).toBe(true));
  it('accepts the limits of number and floor', () => {
    expect(flatSchema.safeParse({ ...flat, number: 'A/1-B2', floor: '-3' }).success).toBe(true);
    expect(flatSchema.safeParse({ ...flat, number: '0123456789', floor: '200' }).success).toBe(true);
  });
  it.each([
    ['number', ''],
    ['number', 'A 302'],
    ['number', '-302'],
    ['number', '12345678901'],
    ['floor', '-4'],
    ['floor', '201'],
    ['floor', '1.5'],
    ['floor', ''],
    ['type', 'CASTLE'],
    ['use', 'MIXED'],
    ['wingId', ''],
    ['area', '0'],
  ])('refuses %s = %j', (key, value) => {
    expect(fields(flatSchema.safeParse({ ...flat, [key]: value }))).toEqual([key]);
  });
  it('defaults the use from the type', () => {
    expect(defaultUseFor('SHOP')).toBe('COMMERCIAL');
    expect(defaultUseFor('OFFICE')).toBe('COMMERCIAL');
    expect(FLAT_TYPES.filter((t) => defaultUseFor(t) === 'RESIDENTIAL')).toHaveLength(9);
  });
});

describe('societySchema (AC-2.1)', () => {
  it('accepts the minimum and a full profile', () => {
    expect(societySchema.safeParse(society).success).toBe(true);
    expect(
      societySchema.safeParse({
        ...society,
        registrationNo: 'PUN/HSG/123',
        registrationDate: '2015-04-01',
        email: 'office@green.example',
        phone: '020 2345 6789',
        pan: 'abcde1234f',
        gstin: '27ABCDE1234F1Z5',
      }).success,
    ).toBe(true);
  });
  it.each([
    ['name', 'A'],
    ['addressLine1', ''],
    ['city', ''],
    ['stateCode', 'XX'],
    ['pinCode', '011001'],
    ['pinCode', '41100'],
    ['email', 'no-at'],
    ['email', 'off\u202Eice@lotus.example'],
    ['email', 'office@lo\u200Btus.example'],
    ['phone', '12345'],
    ['pan', 'ABCDE12345'],
    ['gstin', '27ABCDE1234F1'],
    ['areaBasis', 'WALL'],
    ['registrationDate', '1 April 2015'],
  ])('refuses %s = %j', (key, value) => {
    expect(fields(societySchema.safeParse({ ...society, [key]: value }))).toEqual([key]);
  });
  it('has the 36 states and union territories', () => expect(new Set(INDIAN_STATES.map((s) => s.code)).size).toBe(36));
});

describe('isIndianPhone', () => {
  it.each(['9876543210', '+91 98765 43210', '098765 43210', '919876543210', '(022) 2345 6789'])('accepts %j', (v) => {
    expect(isIndianPhone(v)).toBe(true);
  });
  it.each(['', '0123456789', '12345', '+1 9876543210'])('refuses %j', (v) => expect(isIndianPhone(v)).toBe(false));
});
