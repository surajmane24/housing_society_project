import { describe, expect, it } from 'vitest';
import { DASHBOARD_LINKS } from '../constants';
import { createI18n } from '../i18n';
import { closedHowText, flatsText, leadsTo, paymentsText, signedAmount } from './figures';

const t = createI18n('en').t;

describe('words around a figure, web and phone (F-012)', () => {
  it('a negative amount has the minus sign for the eye and the word for the ear (AC-5.4)', () => {
    expect(signedAmount('-61450.75', t)).toEqual({ value: '\u2212₹61,450.75', spoken: 'minus ₹61,450.75' });
    expect(signedAmount('417999.25', t)).toEqual({ value: '₹4,17,999.25', spoken: '₹4,17,999.25' });
    expect(signedAmount('0.00', t)).toEqual({ value: '₹0.00', spoken: '₹0.00' });
  });

  it('one flat, one payment, and more or none', () => {
    expect([0, 1, 37].map((n) => flatsText(n, t))).toEqual(['0 flats', '1 flat', '37 flats']);
    expect([0, 1, 412].map((n) => paymentsText(n, t))).toEqual(['0 payments', '1 payment', '412 payments']);
  });

  it('how the complaints were closed', () => {
    expect(closedHowText({ total: 26, confirmed: 15, auto: 9, withdrawn: 2 }, t)).toBe(
      'Confirmed by the resident 15 · closed automatically 9 · withdrawn by the resident 2',
    );
  });

  it('every link says which list it opens, in every language', () => {
    expect(leadsTo('/dues', 'totalDues', t)).toEqual({ href: '/dues', opens: 'open the dues list' });
    for (const language of ['en', 'hi', 'mr'] as const)
      for (const name of Object.keys(DASHBOARD_LINKS) as (keyof typeof DASHBOARD_LINKS)[])
        expect(leadsTo('/x', name, createI18n(language).t).opens).not.toContain('dashboard.open');
  });
});
