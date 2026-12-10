/** Constants shared by web and mobile. Keep in step with the backend (`PageQuery`, `BusinessTime`, `RequestIdFilter`). */
export const PAGE_SIZE_DEFAULT = 20;
export const PAGE_SIZE_MAX = 100;
export const BUSINESS_TIME_ZONE = 'Asia/Kolkata';
export const CURRENCY = 'INR';
export const SUPPORTED_LANGUAGES = ['en', 'hi', 'mr'] as const;
export type LanguageCode = (typeof SUPPORTED_LANGUAGES)[number];
export const REQUEST_ID_HEADER = 'X-Request-Id';
