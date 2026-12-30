import { describe, expect, it } from 'vitest';
import { cancelChargeSchema, chargeBody, chargeFormSchema, checkCharge, type ChargeFormValues } from './charges';

/** The same cases as the backend `OneTimeChargeRulesTest` (F-006 AC-1.3, design 3.3). */
const DATES = { min: '2026-12-23', max: '2027-02-21' };
const FLAT = '11111111-1111-4111-8111-111111111111';
const good: ChargeFormValues = {
  title: 'Lift repair',
  category: 'REPAIRS',
  description: '',
  method: 'FIXED_PER_FLAT',
  rate: '1000.00',
  appliesTo: 'ALL_FLATS',
  flatIds: [],
  dueDate: '2027-01-07',
};
const errors = (patch: Partial<ChargeFormValues>) => checkCharge({ ...good, ...patch }, DATES);

describe('one-time charge form (AC-1.3)', () => {
  it('accepts a good form', () => {
    expect(errors({})).toEqual({});
    expect(chargeFormSchema(DATES).safeParse(good).success).toBe(true);
  });

  it('title: required, 3 to 60 characters after trimming, no control or format characters', () => {
    expect(errors({ title: '   ' })).toEqual({ title: 'validation.required' });
    expect(errors({ title: ' ab ' })).toEqual({ title: 'validation.size' });
    expect(errors({ title: 'abc' })).toEqual({});
    expect(errors({ title: 'x'.repeat(60) })).toEqual({});
    expect(errors({ title: 'x'.repeat(61) })).toEqual({ title: 'validation.size' });
    expect(errors({ title: 'Lift\nrepair' })).toEqual({ title: 'validation.text' });
    expect(errors({ title: `Lift${String.fromCodePoint(0x202e)}repair` })).toEqual({ title: 'validation.text' });
  });

  it('counts characters as the server and the database do: an emoji and a Devanagari sign are one each (B-050, D-32)', () => {
    const size = { title: 'validation.size' };
    expect(errors({ title: '\u{1f389}a' }), 'two characters, three units').toEqual(size);
    expect(errors({ title: '\u{1f389}ab' })).toEqual({});
    expect(errors({ title: '\u{1f389}'.repeat(60) })).toEqual({});
    expect(errors({ title: '\u{1f389}'.repeat(61) })).toEqual(size);
    expect(errors({ title: 'कर' })).toEqual(size);
    expect(errors({ title: 'लिफ्ट दुरुस्ती' })).toEqual({});
    expect(errors({ title: 'होली का त्योहार' })).toEqual({});
    expect(errors({ title: 'र'.repeat(60) })).toEqual({});
    expect(errors({ title: 'र'.repeat(61) })).toEqual(size);
    expect(errors({ title: 'ab\u00a0\u00a0' }), 'other spaces at the ends').toEqual(size);
    expect(errors({ title: '\u00a0\u3000' })).toEqual({ title: 'validation.required' });
    expect(errors({ description: '\u{1f389}'.repeat(200) })).toEqual({});
    expect(errors({ description: '\u{1f389}'.repeat(201) })).toEqual({ description: 'validation.size' });
    expect(chargeBody({ ...good, title: '\u00a0Lift \u{1f389}\u3000' }).title).toBe('Lift \u{1f389}');
  });

  it('title and description may hold HTML and Devanagari: they are shown as typed (AC-6.4)', () => {
    expect(errors({ title: '<b>A & B</b>', description: 'गणेश उत्सव' })).toEqual({});
  });

  it('description: at most 200 characters, no control characters', () => {
    expect(errors({ description: 'x'.repeat(200) })).toEqual({});
    expect(errors({ description: 'x'.repeat(201) })).toEqual({ description: 'validation.size' });
    expect(errors({ description: 'a\tb' })).toEqual({ description: 'validation.text' });
  });

  it('amount: a limit for each method, at most two decimals', () => {
    for (const rate of ['0.01', '9999999.99', '10.500', '7']) expect(errors({ rate }), rate).toEqual({});
    for (const rate of ['0.00', '-1.00', '10000000.00'])
      expect(errors({ rate }), rate).toEqual({ rate: 'validation.rateRange' });
    for (const rate of ['10.555', '1e2', '1,000', 'abc', '.5', '5.'])
      expect(errors({ rate }), rate).toEqual({ rate: 'validation.money' });
    expect(errors({ rate: ' ' })).toEqual({ rate: 'validation.required' });
    expect(errors({ method: 'PER_SQFT', rate: '1000.00' })).toEqual({});
    expect(errors({ method: 'PER_SQFT', rate: '1000.01' })).toEqual({ rate: 'validation.rateRange' });
  });

  it('due date: from today to 60 days later, by the dates of the server', () => {
    expect(errors({ dueDate: DATES.min })).toEqual({});
    expect(errors({ dueDate: DATES.max })).toEqual({});
    expect(errors({ dueDate: '2026-12-22' })).toEqual({ dueDate: 'validation.dateRange' });
    expect(errors({ dueDate: '2027-02-22' })).toEqual({ dueDate: 'validation.dateRange' });
    expect(errors({ dueDate: '' })).toEqual({ dueDate: 'validation.required' });
  });

  it('flats: at least one different flat for "Selected flats", none for "All flats"', () => {
    const selected = (flatIds: string[]) => errors({ appliesTo: 'SELECTED_FLATS', flatIds });
    expect(selected([])).toEqual({ flatIds: 'validation.flatsRequired' });
    expect(selected([FLAT])).toEqual({});
    expect(selected([FLAT, FLAT])).toEqual({ flatIds: 'validation.duplicate' });
    expect(selected(Array.from({ length: 5000 }, (_, i) => `f${i}`))).toEqual({});
    expect(selected(Array.from({ length: 5001 }, (_, i) => `f${i}`))).toEqual({ flatIds: 'validation.size' });
    expect(errors({ flatIds: [FLAT] })).toEqual({ flatIds: 'validation.flatsNotForAll' });
  });

  it('names every wrong field at once', () => {
    expect(errors({ title: '', category: '', rate: '', dueDate: '', appliesTo: 'SELECTED_FLATS' })).toEqual({
      title: 'validation.required',
      category: 'validation.required',
      rate: 'validation.required',
      dueDate: 'validation.required',
      flatIds: 'validation.flatsRequired',
    });
  });

  it('per unit and rented flats are not possible', () => {
    const parse = (patch: object) =>
      chargeFormSchema(DATES)
        .safeParse({ ...good, ...patch })
        .error?.issues.map((i) => i.message);
    expect(parse({ method: 'PER_UNIT' })).toEqual(['validation.methodNotAllowed']);
    expect(parse({ appliesTo: 'RENTED_FLATS' })).toEqual(['validation.appliesToNotAllowed']);
  });
});

describe('chargeBody', () => {
  it('trims, leaves out an empty description, and sends flats only for "Selected flats"', () => {
    expect(chargeBody({ ...good, title: ' Lift ', description: '  ', flatIds: [FLAT] })).toEqual({
      title: 'Lift',
      category: 'REPAIRS',
      method: 'FIXED_PER_FLAT',
      rate: '1000.00',
      appliesTo: 'ALL_FLATS',
      dueDate: '2027-01-07',
    });
    expect(chargeBody({ ...good, description: ' SGM ', appliesTo: 'SELECTED_FLATS', flatIds: [FLAT] })).toMatchObject({
      description: 'SGM',
      flatIds: [FLAT],
    });
  });
});

describe('cancelChargeSchema (AC-5.3)', () => {
  const messages = (reason: string, typed: string) =>
    cancelChargeSchema(248)
      .safeParse({ reason, typed })
      .error?.issues.map((i) => i.message);
  it('needs a reason of 5 to 200 characters and the number of live bills', () => {
    expect(messages('Wrong amount', ' 248 ')).toBeUndefined();
    expect(messages('abcd', '248')).toEqual(['validation.size']);
    expect(messages('x'.repeat(201), '248')).toEqual(['validation.size']);
    expect(messages('Wrong amount', '247')).toEqual(['validation.confirmBills']);
    expect(messages('Wrong amount', '')).toEqual(['validation.confirmBills']);
  });
});
