import { describe, expect, it } from 'vitest';
import { formatInr } from './money';

describe('formatInr (AC-7.6)', () => {
  it.each([
    ['0', '₹0.00'],
    ['5', '₹5.00'],
    ['99999.9', '₹99,999.90'],
    ['123456.5', '₹1,23,456.50'],
    ['10000000', '₹1,00,00,000.00'],
    ['-1500', '-₹1,500.00'],
    ['1000', '₹1,000.00'],
    ['100', '₹100.00'],
    ['0.5', '₹0.50'],
    ['-0.00', '₹0.00'],
    ['00012.30', '₹12.30'],
  ])('%s -> %s', (input, expected) => expect(formatInr(input)).toBe(expected));

  it.each(['1234567.891', '', 'abc', '1,000', '1e5', '.5', '1.'])('rejects %j', (input) => {
    expect(() => formatInr(input)).toThrow(RangeError);
  });

  it('keeps paise exact for very large amounts (no float)', () => {
    expect(formatInr('12345678901234567890.07')).toBe('₹1,23,45,67,89,01,23,45,67,890.07');
  });
});
