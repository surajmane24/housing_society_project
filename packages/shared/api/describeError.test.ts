import { describe, expect, it } from 'vitest';
import { createI18n } from '../i18n';
import { ApiError, describeError, fieldErrorTexts, networkApiError } from './errors';

const i18n = createI18n('en', { onMissingKey: () => {} });
const t = i18n.t.bind(i18n) as unknown as Parameters<typeof describeError>[1];

describe('describeError (AC-8.8)', () => {
  it('uses the translation of the code and hands it the extra properties', () => {
    const wrong = new ApiError({
      status: 400,
      code: 'OTP_INCORRECT',
      message: 'server text',
      details: { triesLeft: 3 },
    });
    expect(describeError(wrong, t)).toBe('Wrong code. Tries left: 3.');
    const limit = new ApiError({ status: 429, code: 'RATE_LIMITED', message: 'x', details: { retryAfterSeconds: 42 } });
    expect(describeError(limit, t)).toBe('Please wait 45 seconds before you ask for a new code.');
  });

  it('says which limit it was, and uses the general text for a limit without its own (F-025)', () => {
    const limit = (name: string) =>
      new ApiError({
        status: 429,
        code: 'RATE_LIMITED',
        message: 'x',
        details: { retryAfterSeconds: 42, limit: name },
      });
    expect(describeError(limit('EMAIL_CHANGE'), t)).toBe(
      'You started this change too often today. Please try again in 45 seconds.',
    );
    expect(describeError(limit('ADMIN_ACTIONS'), t)).toContain('You changed too many people in one hour.');
    expect(describeError(limit('FAMILY_ADD'), t)).toBe(
      'You tried to add family members too often today. Please try again in 45 seconds.',
    );
    expect(describeError(limit('OTHER'), t)).toBe('Please wait 45 seconds before you ask for a new code.');
  });

  it('falls back to the text of the server for a code without translation', () => {
    expect(describeError(new ApiError({ status: 409, code: 'SOMETHING_NEW', message: 'Server says no' }), t)).toBe(
      'Server says no',
    );
  });

  it('has a text for a network failure and for anything else', () => {
    expect(describeError(networkApiError(new TypeError('x')), t)).toContain('cannot be reached');
    expect(describeError(new Error('boom'), t)).toBe('Something went wrong. Please try again.');
  });
});

describe('fieldErrorTexts', () => {
  const t = (key: string, o?: { defaultValue?: string }) =>
    key === 'validation.mobile' ? 'Bad number' : (o?.defaultValue ?? key);
  it('maps field errors to texts and ignores other errors', () => {
    const error = new ApiError({
      status: 400,
      code: 'VALIDATION_FAILED',
      message: 'x',
      fieldErrors: [
        { field: 'mobile', messageKey: 'validation.mobile', message: 'bad' },
        { field: 'name', messageKey: 'validation.unknown', message: 'Server text' },
      ],
    });
    expect(fieldErrorTexts(error, t)).toEqual({ mobile: 'Bad number', name: 'Server text' });
    expect(fieldErrorTexts(new Error('x'), t)).toEqual({});
  });
});
