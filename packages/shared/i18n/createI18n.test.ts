import { describe, expect, it, vi } from 'vitest';
import { createI18n } from './createI18n';
import { LANGUAGES } from './languages';

describe('createI18n (AC-7.4, AC-7.5, E-7)', () => {
  it('translates in Hindi and Marathi with the Devanagari test lines', () => {
    expect(createI18n('hi').t('test.devanagari')).toBe('हिंदी परीक्षण — क्षत्रिय, ज्ञान, श्री');
    expect(createI18n('mr').t('test.devanagari')).toBe('मराठी चाचणी — ळ, क्ष, ज्ञ');
  });
  it('falls back to English for a key missing in Hindi', () => {
    expect(createI18n('hi').t('starter.version')).toBe('Version');
  });
  it('reports a key that exists in no language', () => {
    const missing = vi.fn();
    expect(createI18n('hi', { onMissingKey: missing }).t('no.such.key')).toBe('no.such.key');
    expect(missing).toHaveBeenCalledWith('no.such.key', expect.any(String));
  });
  it('an unknown language uses English', () => expect(createI18n('fr').t('app.name')).toBe('HSP'));
  it('lists every supported language once', () => expect(LANGUAGES.map((l) => l.code)).toEqual(['en', 'hi', 'mr']));
});
