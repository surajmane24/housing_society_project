import { describe, expect, it } from 'vitest';
import { billLineBasis, billPaymentLabel, rateText } from './billing';

describe('billLineBasis', () => {
  it('shows area times rate, units times rate, or the fixed word', () => {
    expect(billLineBasis({ method: 'PER_SQFT', quantity: '850.00', rate: '2.75' }, 'fixed')).toBe(
      '850.00 sq.ft × ₹2.75',
    );
    expect(billLineBasis({ method: 'PER_UNIT', quantity: '2.00', rate: '500.00' }, 'fixed')).toBe('2 × ₹500.00');
    expect(billLineBasis({ method: 'FIXED_PER_FLAT', quantity: '1.00', rate: '500.00' }, 'fixed')).toBe('fixed');
    expect(billLineBasis({}, 'fixed')).toBe('fixed');
  });
});

describe('rateText', () => {
  const words = { residential: 'Residential', commercial: 'Commercial', perUnit: 'per unit' };
  it('lists the rates that exist', () => {
    expect(rateText({ residentialRate: '2.75', commercialRate: '5.00' }, words)).toBe(
      'Residential ₹2.75 · Commercial ₹5.00',
    );
    expect(rateText({ unitRate: '500' }, words)).toBe('₹500.00 per unit');
    expect(rateText(undefined, words)).toBe('');
  });
});

describe('billPaymentLabel (F-005 AC-7.1)', () => {
  const t = (k: string) =>
    ({ UNPAID: 'Unpaid', PARTLY_PAID: 'Partly paid', PAID: 'Paid', OVERDUE: 'Overdue' })[k.split('.')[2] ?? ''] ?? k;
  it('shows the status, and Overdue next to it, never instead of it', () => {
    expect(billPaymentLabel(t, 'UNPAID', false)).toBe('Unpaid');
    expect(billPaymentLabel(t, 'PARTLY_PAID', true)).toBe('Partly paid · Overdue');
    expect(billPaymentLabel(t, 'UNPAID', true)).toBe('Unpaid · Overdue');
    expect(billPaymentLabel(t, undefined, true)).toBe('');
  });
});
