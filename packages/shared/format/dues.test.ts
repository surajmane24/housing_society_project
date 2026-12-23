import { describe, expect, it } from 'vitest';
import { billPaymentStatusKey, dueLabel, isSettledInFull } from './dues';

const before = (d: string) => `Dues before ${d}`;
describe('dueLabel', () => {
  it('names opening dues, bills and the advance', () => {
    expect(dueLabel({ kind: 'OTHER' }, before, 'Advance', 'Other dues of the flat')).toBe('Other dues of the flat');
    expect(dueLabel({ kind: 'OPENING', duesBefore: '2026-12-01' }, before, 'Advance')).toBe('Dues before 01-Dec-2026');
    expect(
      dueLabel({ kind: 'BILL', billNumber: '2026-27/000123', billingMonth: '2026-12' }, before, 'Advance'),
    ).toContain('2026-27/000123 · ');
    expect(dueLabel({ kind: 'ADVANCE' }, before, 'Advance')).toBe('Advance');
  });
  it('names a one-time bill by its title, never with an empty month (F-006 AC-3.8)', () => {
    const due = { kind: 'BILL', billKind: 'ONE_TIME', billNumber: '2026-27/000512' } as const;
    expect(dueLabel({ ...due, title: 'Lift repair contribution' }, before, 'Advance')).toBe(
      '2026-27/000512 · Lift repair contribution',
    );
    expect(dueLabel(due, before, 'Advance')).toBe('2026-27/000512');
  });
  it('has a key for every status and for none', () => {
    expect(billPaymentStatusKey('PARTLY_PAID')).toBe('payments.billStatus.PARTLY_PAID');
    expect(billPaymentStatusKey(undefined)).toBe('payments.billStatus.NONE');
  });
});

describe('isSettledInFull (F-005 AC-3.2)', () => {
  it('is true only when nothing is left', () => {
    expect(isSettledInFull('0.00')).toBe(true);
    expect(isSettledInFull('0')).toBe(true);
    expect(isSettledInFull(undefined)).toBe(true);
    expect(isSettledInFull('0.01')).toBe(false);
    expect(isSettledInFull('3337.50')).toBe(false);
  });
});
