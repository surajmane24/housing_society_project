import { describe, expect, it } from 'vitest';
import { checkPayment, paymentBody, reverseReasonSchema, type PaymentFormValues } from './payments';

const today = '2026-12-20';
const base: PaymentFormValues = {
  amount: '100.00',
  mode: 'UPI',
  receivedOn: today,
  reference: 'abc123',
  chequeNumber: '',
  chequeDate: '',
  bankName: '',
  receivedFrom: 'Asha Patil',
  remark: '',
};
const check = (patch: Partial<PaymentFormValues>) => checkPayment({ ...base, ...patch }, today);

describe('checkPayment: the same rules as the server', () => {
  it('accepts a good form', () => {
    expect(check({})).toEqual({});
  });

  it.each([
    ['0.00', 'validation.money'],
    ['0.001', 'validation.money'],
    ['-5', 'validation.money'],
    ['10000000.00', 'validation.money'],
    ['1e8', 'validation.money'],
    ['1e2', 'validation.money'],
    ['1E2', 'validation.money'],
    ['', 'validation.required'],
  ])('amount %s is refused', (amount, key) => expect(check({ amount }).amount).toBe(key));

  it.each(['0.01', '9999999.99', '12', '12.5'])('amount %s is accepted', (amount) =>
    expect(check({ amount }).amount).toBeUndefined(),
  );

  it('cash: below 2,00,000 is fine, 2,00,000.00 is not, other modes have no limit', () => {
    expect(check({ mode: 'CASH', reference: '', amount: '199999.99' })).toEqual({});
    expect(check({ mode: 'CASH', reference: '', amount: '200000.00' }).amount).toBe('validation.cashLimit');
    expect(check({ amount: '200000.00' })).toEqual({});
  });

  it('received date: today and 365 days back are fine; tomorrow and 366 days back are not', () => {
    expect(check({ receivedOn: today })).toEqual({});
    expect(check({ receivedOn: '2025-12-20' })).toEqual({});
    expect(check({ receivedOn: '2026-12-21' }).receivedOn).toBe('validation.dateFuture');
    expect(check({ receivedOn: '2025-12-19' }).receivedOn).toBe('validation.receivedTooOld');
  });

  it('reference: 6 to 35 letters and digits, lower case is cleaned, other modes may not have one', () => {
    expect(check({ reference: 'ABC12' }).reference).toBe('validation.reference');
    expect(check({ reference: 'A'.repeat(35) })).toEqual({});
    expect(check({ reference: 'A'.repeat(36) }).reference).toBe('validation.reference');
    expect(check({ reference: 'ABC-123456' }).reference).toBe('validation.reference');
    expect(check({ reference: '' }).reference).toBe('validation.required');
    expect(check({ mode: 'CASH' }).reference).toBe('validation.fieldNotForMode');
  });

  it('cheque: 6 digits, a date within 3 months before the day of receipt and not after it, a bank', () => {
    const cheque: Partial<PaymentFormValues> = {
      mode: 'CHEQUE',
      reference: '',
      chequeNumber: '000123',
      chequeDate: today,
      bankName: 'State Bank',
    };
    expect(check(cheque)).toEqual({});
    expect(check({ ...cheque, chequeNumber: '00123' }).chequeNumber).toBe('validation.chequeNumber');
    expect(check({ ...cheque, chequeNumber: '' }).chequeNumber).toBe('validation.required');
    expect(check({ ...cheque, chequeDate: '2026-09-20' })).toEqual({});
    expect(check({ ...cheque, chequeDate: '2026-09-19' }).chequeDate).toBe('validation.chequeDate');
    expect(check({ ...cheque, receivedOn: '2026-12-19', chequeDate: today }).chequeDate).toBe('validation.chequeDate');
    expect(check({ ...cheque, bankName: 'X' }).bankName).toBe('validation.size');
    expect(check({ ...cheque, bankName: '' }).bankName).toBe('validation.required');
    expect(check({ ...cheque, chequeDate: '' }).chequeDate).toBe('validation.required');
  });

  it('cheque fields on another mode are refused', () => {
    const e = check({ chequeNumber: '000123', chequeDate: today, bankName: 'Bank' });
    expect(e).toMatchObject({
      chequeNumber: 'validation.fieldNotForMode',
      chequeDate: 'validation.fieldNotForMode',
      bankName: 'validation.fieldNotForMode',
    });
  });

  it('payer and remark: size and characters', () => {
    expect(check({ receivedFrom: 'A' }).receivedFrom).toBe('validation.size');
    expect(check({ receivedFrom: '  ' }).receivedFrom).toBe('validation.required');
    expect(check({ receivedFrom: 'Asha\u202Epatil' }).receivedFrom).toBe('validation.text');
    expect(check({ remark: 'x'.repeat(201) }).remark).toBe('validation.size');
    expect(check({ remark: '<b>A & B</b> %s ${x}' })).toEqual({});
  });
});

describe('paymentBody', () => {
  it('trims, upper-cases the reference and leaves out what the mode does not use', () => {
    expect(paymentBody('f1', { ...base, reference: ' abc123 ', remark: ' ', chequeNumber: '000123' })).toEqual({
      flatId: 'f1',
      amount: '100.00',
      mode: 'UPI',
      receivedOn: today,
      reference: 'ABC123',
      chequeNumber: undefined,
      chequeDate: undefined,
      bankName: undefined,
      receivedFrom: 'Asha Patil',
      remark: undefined,
      confirmDuplicateReference: false,
    });
  });
});

describe('reverseReasonSchema', () => {
  it('needs a kind and 5 to 200 characters', () => {
    expect(reverseReasonSchema.safeParse({ kind: 'PAYMENT_FAILED', reason: 'abcd' }).success).toBe(false);
    expect(reverseReasonSchema.safeParse({ kind: 'PAYMENT_FAILED', reason: 'Cheque bounced' }).success).toBe(true);
    expect(reverseReasonSchema.safeParse({ kind: 'OTHER', reason: 'Cheque bounced' }).success).toBe(false);
  });
});
