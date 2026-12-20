import { describe, expect, it } from 'vitest';
import { billPaymentStatusKey, dueLabel } from './dues';

const before = (d: string) => `Dues before ${d}`;
describe('dueLabel', () => {
  it('names opening dues, bills and the advance', () => {
    expect(dueLabel({ kind: 'OPENING', duesBefore: '2026-12-01' }, before, 'Advance')).toBe('Dues before 01-Dec-2026');
    expect(
      dueLabel({ kind: 'BILL', billNumber: '2026-27/000123', billingMonth: '2026-12' }, before, 'Advance'),
    ).toContain('2026-27/000123 · ');
    expect(dueLabel({ kind: 'ADVANCE' }, before, 'Advance')).toBe('Advance');
  });
  it('has a key for every status and for none', () => {
    expect(billPaymentStatusKey('PARTLY_PAID')).toBe('payments.billStatus.PARTLY_PAID');
    expect(billPaymentStatusKey(undefined)).toBe('payments.billStatus.NONE');
  });
});
