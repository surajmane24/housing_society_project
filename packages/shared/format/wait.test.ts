import { describe, expect, it } from 'vitest';
import { ApiError, describeError } from '../api/errors';
import { createI18n } from '../i18n';
import { formatWait, waitAmount } from './wait';

const i18n = createI18n('en', { onMissingKey: () => {} });
const t = i18n.t.bind(i18n) as unknown as Parameters<typeof formatWait>[1];

describe('formatWait (F-002/BUG-1)', () => {
  it.each([
    [1, '5 seconds'],
    [42, '45 seconds'],
    [45, '45 seconds'],
    [46, '50 seconds'],
    [90, '90 seconds'],
    [91, '2 minutes'],
    [120, '2 minutes'],
    [121, '3 minutes'],
    [2999, '50 minutes'],
    [3600, '60 minutes'],
    [5400, '90 minutes'],
    [5401, 'about 2 hours'],
    [81419, 'about 23 hours'],
    [86400, 'about 24 hours'],
  ])('%s s is shown as %s', (seconds, text) => {
    expect(formatWait(seconds, t)).toBe(text);
  });

  it('is never smaller than the real time and never a singular', () => {
    for (let s = 1; s <= 90_000; s += 7) {
      const { unit, amount } = waitAmount(s);
      const real = unit === 'seconds' ? amount : unit === 'minutes' ? amount * 60 : amount * 3600;
      expect(real).toBeGreaterThanOrEqual(s);
      expect(amount).toBeGreaterThanOrEqual(2);
    }
  });

  it('handles odd values', () => {
    expect(formatWait(0, t)).toBe('5 seconds');
    expect(formatWait(Number.NaN, t)).toBe('5 seconds');
  });
});

describe('the limit messages use the formatter', () => {
  it('RATE_LIMITED and TOO_MANY_WRONG_CODES show 50 minutes for 2999 s and about 23 hours for 81419 s', () => {
    const rate = new ApiError({
      status: 429,
      code: 'RATE_LIMITED',
      message: 'x',
      details: { retryAfterSeconds: 2999 },
    });
    expect(describeError(rate, t)).toBe('Please wait 50 minutes before you ask for a new code.');
    const wrong = new ApiError({
      status: 429,
      code: 'TOO_MANY_WRONG_CODES',
      message: 'x',
      details: { retryAfterSeconds: 81419 },
    });
    expect(describeError(wrong, t)).toContain('Please try again in about 23 hours, or use another connection');
    expect(describeError(wrong, t)).toContain('mobile data instead of Wi-Fi');
  });
});
