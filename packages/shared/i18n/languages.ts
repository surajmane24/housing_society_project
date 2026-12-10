import type { LanguageCode } from '../constants';

/** The single list of languages offered in the apps. Adding a language: one JSON file + one entry here. */
export const LANGUAGES: ReadonlyArray<{ code: LanguageCode; nativeName: string }> = [
  { code: 'en', nativeName: 'English' },
  { code: 'hi', nativeName: 'हिन्दी' },
  { code: 'mr', nativeName: 'मराठी' },
];
