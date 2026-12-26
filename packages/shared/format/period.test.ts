import { describe, expect, it } from 'vitest';
import { formatInrSigned } from './money';
import { financialYearOf, periodDays, selectableFinancialYears, selectableMonths } from './period';

describe('periods of the figures (F-012 AC-3.7, 3.8, 4.10; the same rule as ReportPeriod)', () => {
  it('the newest month is the month of India, also one minute before and after midnight', () => {
    expect(selectableMonths(new Date('2026-12-31T18:20:00Z'))[0]).toBe('2026-12'); // 23:50 in India
    expect(selectableMonths(new Date('2026-12-31T18:40:00Z'))[0]).toBe('2027-01'); // 00:10 in India
  });

  it('60 months can be chosen: the current one and 59 before it, no future', () => {
    const months = selectableMonths(new Date('2026-12-26T06:00:00Z'));
    expect(months).toHaveLength(60);
    expect(new Set(months).size).toBe(60);
    expect([months[0], months[1], months[59]]).toEqual(['2026-12', '2026-11', '2022-01']);
  });

  it('March and April are in two financial years', () => {
    expect(financialYearOf('2027-03')).toBe('2026-27');
    expect(financialYearOf('2027-04')).toBe('2027-28');
    expect(financialYearOf('2099-04')).toBe('2099-00');
  });

  it('a financial year can be chosen when one of its months can', () => {
    expect(selectableFinancialYears(new Date('2026-12-26T06:00:00Z'))).toEqual([
      '2026-27',
      '2025-26',
      '2024-25',
      '2023-24',
      '2022-23',
      '2021-22', // January to March 2022
    ]);
    expect(selectableFinancialYears(new Date('2027-03-15T06:00:00Z'))).toHaveLength(5); // exactly April 2022 to March 2027
  });

  it('the days of a period, with every length of a month', () => {
    const days = (value: string) => periodDays({ kind: 'MONTH', value });
    expect(days('2026-12')).toEqual({ from: '2026-12-01', to: '2026-12-31' });
    expect(days('2026-11').to).toBe('2026-11-30');
    expect(days('2027-02').to).toBe('2027-02-28');
    expect(days('2028-02').to).toBe('2028-02-29');
    expect(periodDays({ kind: 'FINANCIAL_YEAR', value: '2026-27' })).toEqual({ from: '2026-04-01', to: '2027-03-31' });
  });
});

describe('formatInrSigned (AC-5.4)', () => {
  it('a negative amount has a minus sign (U+2212) before the rupee sign, not a hyphen', () => {
    expect(formatInrSigned('-12000')).toBe('\u2212₹12,000.00');
    expect(formatInrSigned('-61450.75')).toBe('\u2212₹61,450.75');
  });
  it('any other amount is as everywhere, and zero has no sign', () => {
    expect(formatInrSigned('417999.25')).toBe('₹4,17,999.25');
    expect(formatInrSigned('-0.00')).toBe('₹0.00');
    expect(() => formatInrSigned('1e2')).toThrow(RangeError);
  });
});
