import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import {
  checkExpense,
  EXPENSE_CATEGORIES,
  expenseBody,
  expenseDateLimits,
  expenseSearch,
  type ExpenseFormValues,
} from './expenses';

const EMOJI = '\u{1F600}';
const good: ExpenseFormValues = {
  expenseDate: '2026-12-23',
  category: 'WATER',
  vendor: 'Tanker',
  amount: '1',
  description: '',
  billNumber: '',
  paymentMode: '',
  paymentReference: '',
};
// The same file as the Java test ExpenseRulesTest: the form refuses exactly what the server refuses
const data = JSON.parse(readFileSync(new URL('../test-fixtures/expense-rules.json', import.meta.url), 'utf8')) as {
  today: string;
  cases: { field: keyof ExpenseFormValues; value: string; key: string | null; note: string }[];
};

describe('checkExpense (F-007 AC-1.4 to 1.6, the same answers as the backend)', () => {
  it.each(data.cases)('$field: $note', ({ field, value, key }) => {
    expect(checkExpense({ ...good, [field]: value }, data.today)).toEqual(key ? { [field]: key } : {});
  });

  // AC-B059.2: the amount as people write it; the text says what to change
  it.each(['12,500.00', '1,00,000', '12.500,00', ' 1,5 '])('an amount with commas is named as such: %s', (amount) => {
    expect(checkExpense({ ...good, amount }, data.today)).toEqual({ amount: 'validation.amountCommas' });
  });
  it.each(['1e3', 'a,b', '1.234', '-1,000'])('other wrong amounts keep their text: %s', (amount) => {
    expect(checkExpense({ ...good, amount }, data.today)).toEqual({ amount: 'validation.amountRange' });
  });

  it('names every wrong field at once', () => {
    const empty = { ...good, expenseDate: '', category: '', vendor: '', amount: '' };
    expect(checkExpense(empty, data.today)).toEqual({
      expenseDate: 'validation.required',
      category: 'validation.required',
      vendor: 'validation.required',
      amount: 'validation.required',
    });
  });

  it.each(['1e2', '1E2', '₹5', '.5', '5.', '+5', 'abc', '१२', '0x10', 'Infinity'])(
    'refuses the amount %s',
    (amount) => {
      expect(checkExpense({ ...good, amount }, data.today)).toEqual({ amount: 'validation.amountRange' });
    },
  );

  it('the oldest date in a leap year is 365 days back, not one calendar year', () => {
    expect(expenseDateLimits('2028-03-01')).toEqual({ min: '2027-03-02', max: '2028-03-01' });
  });

  it('knows the 14 categories in the order of BR-6', () => {
    expect(EXPENSE_CATEGORIES).toHaveLength(14);
    expect(EXPENSE_CATEGORIES.at(-1)).toBe('OTHER');
  });
});

describe('expenseBody', () => {
  it('sends trimmed texts, leaves empty optional fields out and names the wanted files', () => {
    expect(expenseBody({ ...good, vendor: ' Tanker ', amount: ' 12500.50 ', description: '  ' }, ['a'])).toEqual({
      expenseDate: '2026-12-23',
      category: 'WATER',
      vendor: 'Tanker',
      amount: '12500.50',
      fileIds: ['a'],
    });
    expect(
      expenseBody({ ...good, description: ' Pump ', billNumber: '7', paymentMode: 'UPI', paymentReference: 'x' }, []),
    ).toMatchObject({ description: 'Pump', billNumber: '7', paymentMode: 'UPI', paymentReference: 'x', fileIds: [] });
  });
});

describe('expenseSearch (AC-3.3)', () => {
  it('sends a text of 2 to 100 characters, nothing for an empty box, and does not search with anything else', () => {
    expect(expenseSearch('')).toBe('');
    expect(expenseSearch('   ')).toBe('');
    expect(expenseSearch(' ab ')).toBe('ab');
    expect(expenseSearch('100%')).toBe('100%');
    expect(expenseSearch(EMOJI.repeat(100))).toBe(EMOJI.repeat(100));
    for (const bad of ['a', EMOJI, EMOJI.repeat(101), 'a\tb']) expect(expenseSearch(bad)).toBeNull();
  });
});
