import { SUPPORTED_LANGUAGES, type LanguageCode } from '@hsp/shared/constants';

/** First supported language in the phone's preference list (e.g. "hi-IN" -> "hi"), else English. */
export function pickLanguage(deviceLanguageCodes: ReadonlyArray<string | null | undefined>): LanguageCode {
  for (const code of deviceLanguageCodes) {
    const base = code?.split('-')[0];
    if (base && (SUPPORTED_LANGUAGES as readonly string[]).includes(base)) return base as LanguageCode;
  }
  return 'en';
}
