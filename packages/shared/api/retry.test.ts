import { describe, expect, it } from 'vitest';
import { createI18n } from '../i18n';
import { ApiError } from './errors';
import { describeFailedRead, readRetryDelay, requestDefaults, retryWhenRefusedForAMoment } from './retry';

const error = (status: number, code: string, details: Record<string, unknown> = {}) =>
  new ApiError({ status, code, message: 'x', details });
const refused = (limit: string, retryAfterSeconds: unknown = 2) =>
  error(429, 'RATE_LIMITED', { limit, retryAfterSeconds });
const { retry } = requestDefaults.queries;

describe('asking again (AC-B120.9)', () => {
  it.each(['requests-at-a-time', 'file-transfers'])(
    'a read refused with %s is asked again twice, not more',
    (limit) => {
      expect([0, 1, 2, 3].map((failures) => retry(failures, refused(limit)))).toEqual([true, true, false, false]);
      expect([0, 1, 2].map((n) => retryWhenRefusedForAMoment(n, refused(limit)))).toEqual([true, true, false]);
    },
  );

  it.each([
    ['a limit of an hour', refused('uploads', 600)],
    ['the limit of the society', refused('society-busy')],
    ['a limit without a name', error(429, 'RATE_LIMITED', { retryAfterSeconds: 2 })],
    ['a missing right', error(403, 'FORBIDDEN')],
    ['a mistake', error(400, 'VALIDATION_FAILED')],
  ])('%s is not asked again', (_, e) => {
    expect(retry(0, e)).toBe(false);
    expect(retryWhenRefusedForAMoment(0, e)).toBe(false);
  });

  it('a broken connection and a failure of the server are asked again as before', () => {
    for (const e of [error(0, 'NETWORK_ERROR'), error(503, 'SERVICE_UNAVAILABLE'), new Error('x')]) {
      expect([0, 1, 2].map((n) => retry(n, e))).toEqual([true, true, false]);
      expect(retryWhenRefusedForAMoment(0, e)).toBe(false);
      expect([0, 1, 2, 3, 4].map((n) => readRetryDelay(n, e))).toEqual([500, 1000, 2000, 4000, 4000]);
    }
  });

  it('a change is never sent again', () => {
    expect(requestDefaults.mutations.retry).toBe(false);
  });

  it('waits as long as the server says, between one and ten seconds', () => {
    expect(readRetryDelay(0, refused('requests-at-a-time', 2))).toBe(2000);
    expect(readRetryDelay(1, refused('file-transfers', 5))).toBe(5000);
    expect(readRetryDelay(0, refused('requests-at-a-time', 0))).toBe(1000);
    expect(readRetryDelay(0, refused('requests-at-a-time', 999))).toBe(10_000);
    expect(readRetryDelay(0, refused('requests-at-a-time', 'soon'))).toBe(2000);
  });
});

describe('what a screen says when it could not be loaded (B-131)', () => {
  const t = createI18n('en').t;
  const text = (e: unknown) => describeFailedRead(e, t, 'The list could not be loaded.');

  it('a refusal by any limit says how long to wait', () => {
    expect(text(refused('reads', 600))).toBe('Too many requests. Please try again in 10 minutes.');
    expect(text(refused('reads-society', 30))).toBe('Too many requests. Please try again in 30 seconds.');
    expect(text(refused('requests-at-a-time'))).toMatch(/at the same time/);
  });

  it.each([
    [
      'a limit without a name: its text would speak of a login code',
      error(429, 'RATE_LIMITED', { retryAfterSeconds: 2 }),
    ],
    ['a failure of the server', error(500, 'INTERNAL_ERROR')],
    ['something unknown', new Error('x')],
  ])('%s: the text of the screen', (_, e) => expect(text(e)).toBe('The list could not be loaded.'));
});
