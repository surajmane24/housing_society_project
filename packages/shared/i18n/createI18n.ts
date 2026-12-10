import i18next, { type i18n } from 'i18next';
import type { LanguageCode } from '../constants';
import en from './locales/en.json';
import hi from './locales/hi.json';
import mr from './locales/mr.json';

export const resources = {
  en: { translation: en },
  hi: { translation: hi },
  mr: { translation: mr },
} as const;

export interface CreateI18nOptions {
  /** Called for a key that is missing in the active language and in English. Defaults to a console warning in development. */
  onMissingKey?: (key: string, lang: string) => void;
}

/** Returns a ready i18next instance. Missing keys fall back to English (E-7). */
export function createI18n(lang: LanguageCode | string = 'en', options: CreateI18nOptions = {}): i18n {
  const instance = i18next.createInstance();
  const warn =
    options.onMissingKey ??
    (process.env.NODE_ENV === 'production'
      ? undefined
      : (key: string, l: string) => console.warn(`[i18n] missing key "${key}" for "${l}"`));
  void instance.init({
    lng: lang,
    fallbackLng: 'en',
    resources,
    interpolation: { escapeValue: false },
    initAsync: false,
    saveMissing: Boolean(warn),
    missingKeyHandler: warn
      ? (lngs, _ns, key) => warn(key, Array.isArray(lngs) ? (lngs[0] ?? '') : String(lngs))
      : false,
  });
  return instance;
}
