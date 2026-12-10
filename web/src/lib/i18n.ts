import { SUPPORTED_LANGUAGES, type LanguageCode } from '@hsp/shared/constants';

export const LANGUAGE_STORAGE_KEY = 'hsp.lang';

function isSupported(code: string | null | undefined): code is LanguageCode {
  return !!code && (SUPPORTED_LANGUAGES as readonly string[]).includes(code);
}

/** Language to start with: saved choice, then the browser language, then English. */
export function detectLanguage(): LanguageCode {
  if (typeof window === 'undefined') return 'en';
  const saved = window.localStorage.getItem(LANGUAGE_STORAGE_KEY);
  if (isSupported(saved)) return saved;
  const browser = window.navigator.language?.split('-')[0];
  return isSupported(browser) ? browser : 'en';
}

export function saveLanguage(code: LanguageCode): void {
  window.localStorage.setItem(LANGUAGE_STORAGE_KEY, code);
}
