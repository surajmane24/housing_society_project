import { describe, expect, it } from 'vitest';
import { ApiError, describeError } from '../api/errors';
import { createI18n } from '../i18n';
import { formatWait } from './wait';

/**
 * Tester (F-002 fix round, design 14.8 FR-8): the edge values between seconds, minutes and hours, with the real English
 * texts, for both limit messages. Written from the design text, not from the developer's table.
 */
const i18n = createI18n('en', { onMissingKey: () => {} });
const t = i18n.t.bind(i18n) as unknown as Parameters<typeof formatWait>[1];

describe('waiting time, edge values of design 14.8 FR-8', () => {
  it.each([
    [59, '60 seconds'],
    [60, '60 seconds'],
    [61, '65 seconds'],
    [89, '90 seconds'],
    [90, '90 seconds'],
    [91, '2 minutes'],
    [3600, '60 minutes'],
    [89 * 60, '89 minutes'],
    [89 * 60 + 1, '90 minutes'],
    [90 * 60, '90 minutes'],
    [90 * 60 + 1, 'about 2 hours'],
    [91 * 60, 'about 2 hours'],
    [23 * 3600, 'about 23 hours'],
    [81419, 'about 23 hours'],
    [-5, '5 seconds'],
  ])('%s s is shown as "%s"', (seconds, text) => {
    expect(formatWait(seconds, t)).toBe(text);
  });

  it.each(['RATE_LIMITED', 'TOO_MANY_WRONG_CODES'])('%s uses the same formatter at the edges', (code) => {
    for (const [seconds, text] of [
      [59, '60 seconds'],
      [91, '2 minutes'],
      [90 * 60, '90 minutes'],
      [91 * 60, 'about 2 hours'],
    ] as const) {
      const error = new ApiError({ status: 429, code, message: 'x', details: { retryAfterSeconds: seconds } });
      expect(describeError(error, t)).toContain(text);
      expect(describeError(error, t)).not.toMatch(/\{\{|wait\.|\d{3,} seconds/);
    }
  });
});
