import { describe, expect, it } from 'vitest';
import type { StatementLayout } from '../api/statements';
import { issueKeys } from './cleanText';
import {
  bankAccountSchema,
  checkParts,
  layoutProblems,
  lineReceivedFromSchema,
  lineReferenceSchema,
  restToPlace,
  statementFields,
  withAmountForm,
} from './statements';

const problemsOf = (input: unknown) => {
  const r = bankAccountSchema.safeParse(input);
  return r.success ? null : issueKeys(r.error.issues);
};

describe('bank account (AC-1.1)', () => {
  it('takes a short name and the last 4 digits, without the spaces around them', () => {
    expect(bankAccountSchema.parse({ name: '  Saraswat current ', last4: ' 0421 ' })).toEqual({
      name: 'Saraswat current',
      last4: '0421',
    });
    expect(problemsOf({ name: 'बँक चालू खाते', last4: '1234' })).toBeNull();
  });

  it.each([
    ['', 'validation.required'],
    ['A', 'validation.size'],
    ['x'.repeat(41), 'validation.size'],
    ['=cmd', 'validation.text'],
    ['<b>Bank</b>', 'validation.text'],
    ['Bank\u202Ename', 'validation.text'],
  ])('refuses the name %j', (name, message) => expect(problemsOf({ name, last4: '1234' })).toEqual({ name: message }));

  it.each([
    ['', 'validation.required'],
    ['123', 'validation.last4'],
    ['50100012345678', 'validation.last4'],
    ['12a4', 'validation.last4'],
    ['1e24', 'validation.last4'],
    ['१२३४', 'validation.last4'],
  ])('refuses the digits %j, also the whole number', (last4, message) =>
    expect(problemsOf({ name: 'Bank', last4 })).toEqual({ last4: message }),
  );
});

describe('columns (AC-2.3, AC-2.4)', () => {
  const layout: StatementLayout = {
    headingRow: 5,
    amountForm: 'TWO_COLUMNS',
    columns: { date: 0, text: 1, moneyOut: 3, moneyIn: 4, balance: 5 },
  };

  it('needs the date, the bank text and the money in', () => {
    expect(layoutProblems(layout)).toEqual({});
    expect(layoutProblems({ ...layout, columns: {} })).toEqual({
      date: 'validation.required',
      text: 'validation.required',
      moneyIn: 'validation.required',
    });
  });

  it('reads the empty columns of the server as not chosen', () => {
    const columns = { date: 0, text: 1, moneyIn: 2, moneyOut: null, reference: null } as never;
    expect(layoutProblems({ ...layout, columns })).toEqual({});
  });

  it('takes no column twice', () =>
    expect(layoutProblems({ ...layout, columns: { ...layout.columns, balance: 4 } })).toEqual({
      balance: 'validation.columnTwice',
    }));

  it('asks for the amount, and for Dr or Cr only in the form that has it', () => {
    const required = (form: StatementLayout['amountForm']) =>
      statementFields(form).flatMap((f) => (f.required ? [f.field] : []));
    expect(required('ONE_COLUMN_DRCR_COLUMN')).toEqual(['date', 'text', 'amount', 'drCr']);
    expect(required('ONE_COLUMN_CR_SUFFIX')).toEqual(['date', 'text', 'amount']);
  });

  it('leaves no column of another form behind', () => {
    const other = withAmountForm(layout, 'ONE_COLUMN_CR_SUFFIX');
    expect(other.columns).toEqual({ date: 0, text: 1, balance: 5 });
    expect(other.headingRow).toBe(5);
  });
});

describe('what a person types for a line', () => {
  it('stores a reference in upper case and takes an empty one back', () => {
    expect(lineReferenceSchema.parse(' utr123456 ')).toBe('UTR123456');
    expect(lineReferenceSchema.parse('  ')).toBe('');
    expect(lineReferenceSchema.safeParse('12 34 56').success).toBe(false);
    expect(lineReferenceSchema.safeParse('12345').success).toBe(false);
  });

  it('refuses hidden characters in "Received from"', () => {
    expect(lineReceivedFromSchema.parse(' Asha Patil ')).toBe('Asha Patil');
    expect(lineReceivedFromSchema.safeParse('Asha\u200BPatil').success).toBe(false);
    expect(lineReceivedFromSchema.safeParse('x'.repeat(101)).success).toBe(false);
  });
});

describe('split of a line (AC-6.3)', () => {
  it('says what is not placed yet, to the paisa', () => {
    expect(restToPlace('7000.00', ['3500', '3499.99'])).toBe('0.01');
    expect(restToPlace('0.30', ['0.1', '0.2'])).toBe('0.00');
    expect(restToPlace('100.00', ['100.05'])).toBe('-0.05');
    expect(restToPlace('100.00', [''])).toBe('100.00');
    expect(restToPlace('100.00', ['1e2'])).toBeNull();
  });

  it('takes it only when the amounts are exactly what is open', () => {
    const rows = [
      { flatId: 'a', amount: '3500' },
      { flatId: 'b', amount: ' 3500.00 ' },
    ];
    expect(checkParts('7000.00', rows)).toEqual({
      rows: [{}, {}],
      sum: null,
      parts: [
        { flatId: 'a', amount: '3500' },
        { flatId: 'b', amount: '3500.00' },
      ],
    });
    expect(checkParts('7000.01', rows)).toMatchObject({ sum: 'validation.partsSum', parts: null });
  });

  it.each(['1e2', '-5', '1.234', '0', '0.00', '1,000', 'abc', '10000000'])('refuses the amount %s', (amount) =>
    expect(checkParts('100.00', [{ flatId: 'a', amount }])).toMatchObject({
      rows: [{ amount: 'validation.money' }],
      parts: null,
    }),
  );

  it('takes no flat twice, no empty row and at most 10 flats', () => {
    const row = (flatId: string, amount = '10') => ({ flatId, amount });
    expect(checkParts('20.00', [row('a'), row('a')]).rows[1]).toEqual({ flatId: 'validation.flatTwice' });
    expect(checkParts('20.00', [row(''), row('b', '')]).rows).toEqual([
      { flatId: 'validation.required' },
      { amount: 'validation.required' },
    ]);
    const eleven = Array.from({ length: 11 }, (_, i) => row(String(i)));
    expect(checkParts('110.00', eleven).parts).toBeNull();
    expect(checkParts('0.00', []).parts).toBeNull();
  });
});
