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
    // B-091: no place for the code of an address change until tomorrow
    expect(describeError(limit('account-mail'), t)).toBe(
      'No more codes for an address change can be sent today. Nothing was changed. Please try again in 45 seconds.',
    );
    expect(describeError(limit('ADMIN_ACTIONS'), t)).toContain('You changed too many people in one hour.');
    expect(describeError(limit('FAMILY_ADD'), t)).toBe(
      'You tried to add family members too often today. Please try again in 45 seconds.',
    );
    // B-004: every limited request, for example the preview of an import; it is no login code
    expect(describeError(limit('OTHER'), t)).toBe('Too many requests. Please wait a minute and try again.');
  });

  it.each([
    ['en', 'Nothing was changed. Please try again in about 2 hours.'],
    ['hi', 'कुछ भी नहीं बदला गया। कृपया लगभग 2 घंटे बाद फिर कोशिश करें।'],
    ['mr', 'काहीही बदललेले नाही. कृपया सुमारे 2 तास नंतर पुन्हा प्रयत्न करा.'],
  ])(
    '%s: a change of a login address without a place says so and when to try again (B-091, B-113)',
    (language, text) => {
      const other = createI18n(language, { onMissingKey: () => {} });
      const error = new ApiError({
        status: 429,
        code: 'RATE_LIMITED',
        message: 'x',
        details: { retryAfterSeconds: 7200, limit: 'account-mail' },
      });
      expect(describeError(error, other.t.bind(other) as unknown as typeof t)).toContain(text);
    },
  );

  it.each([
    [
      'en',
      'Too many requests. Please wait a minute and try again.',
      'Reminders are being sent, try again in a minute.',
      'The request is too large. Shorten the text and try again.',
    ],
    [
      'hi',
      'बहुत ज़्यादा अनुरोध। कृपया एक मिनट रुककर फिर कोशिश करें।',
      'रिमाइंडर भेजे जा रहे हैं, एक मिनट बाद फिर कोशिश करें।',
      'अनुरोध बहुत बड़ा है। पाठ छोटा करके फिर कोशिश करें।',
    ],
    [
      'mr',
      'खूप जास्त विनंत्या. कृपया एक मिनिट थांबून पुन्हा प्रयत्न करा.',
      'स्मरणपत्रे पाठवली जात आहेत, एका मिनिटानंतर पुन्हा प्रयत्न करा.',
      'विनंती खूप मोठी आहे. मजकूर लहान करून पुन्हा प्रयत्न करा.',
    ],
  ])('has the texts of the request limits in %s (B-004)', (lang, requests, reminders, large) => {
    const own = i18n.getFixedT(lang) as unknown as typeof t;
    const text = (status: number, code: string, details = {}) =>
      describeError(new ApiError({ status, code, message: 'server text', details }), own);
    for (const limit of ['flat-import-preview', 'flat-import-society', 'reads', 'reminder-send']) {
      expect(text(429, 'RATE_LIMITED', { limit, retryAfterSeconds: 30 })).toBe(requests);
    }
    expect(text(409, 'REMINDERS_BUSY')).toBe(reminders);
    expect(text(413, 'REQUEST_TOO_LARGE')).toBe(large);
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
