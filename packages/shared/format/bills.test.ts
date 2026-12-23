import { describe, expect, it } from 'vitest';
import { createI18n } from '../i18n';
import { billHeading, billLabel } from './bills';

const oneTime = { kind: 'ONE_TIME', title: '<b>Lift</b> & pump', category: 'REPAIRS' } as const;

describe('billLabel (F-006 AC-4.3)', () => {
  it('is the month of a monthly bill and the title of a one-time bill, never an empty month', () => {
    expect(billLabel({ kind: 'MONTHLY', billingMonth: '2026-12' })).toBe('December 2026');
    expect(billLabel({ billingMonth: '2026-12' })).toBe('December 2026');
    expect(billLabel(oneTime)).toBe('<b>Lift</b> & pump');
    expect(billLabel({ kind: 'MONTHLY' })).toBe('');
  });
});

describe('billHeading (F-006 AC-4.4)', () => {
  it.each([
    ['en', 'One-time charge · Repairs and works', 'Maintenance bill for December 2026'],
    ['hi', 'एकमुश्त शुल्क · मरम्मत और कार्य', 'December 2026 का रखरखाव बिल'],
    ['mr', 'एकवेळचे शुल्क · दुरुस्ती आणि कामे', 'December 2026 चे देखभाल बिल'],
  ])('%s: names the kind of the bill', (lang, charge, monthly) => {
    const { t } = createI18n(lang);
    expect(billHeading(t, oneTime)).toBe(charge);
    expect(billHeading(t, { kind: 'MONTHLY', billingMonth: '2026-12' })).toBe(monthly);
  });
});
