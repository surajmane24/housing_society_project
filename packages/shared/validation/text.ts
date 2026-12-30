/**
 * Which characters a name or a label may contain (O-S1, AC-1.10, BR-15). The same rule and the same test data
 * (`test-fixtures/safe-text.json`) as the Java class `TextRules` of the backend.
 *
 * Refused: Unicode categories Cc (control), Cf (format, e.g. zero-width space, right-to-left mark), Zl, Zp and lone
 * surrogates. The one exception: ZWNJ (U+200C) and ZWJ (U+200D) between two Devanagari characters (half forms such as
 * "क्‍ष" need them).
 */
const REFUSED = /^[\p{Cc}\p{Cf}\p{Zl}\p{Zp}\p{Cs}]$/u;
const ZWNJ = 0x200c;
const ZWJ = 0x200d;

const isDevanagari = (cp: number | undefined): boolean =>
  cp !== undefined && ((cp >= 0x0900 && cp <= 0x097f) || (cp >= 0xa8e0 && cp <= 0xa8ff));

/** True when the text has no refused character. With `allowLineBreaks` U+000A and U+000D are allowed (D-20). */
export function isSafeText(text: string, options: { allowLineBreaks?: boolean } = {}): boolean {
  const points = Array.from(text);
  for (let i = 0; i < points.length; i++) {
    const char = points[i]!;
    const cp = char.codePointAt(0)!;
    if (
      (cp === ZWNJ || cp === ZWJ) &&
      isDevanagari(points[i - 1]?.codePointAt(0)) &&
      isDevanagari(points[i + 1]?.codePointAt(0))
    ) {
      continue;
    }
    if (options.allowLineBreaks && (cp === 0x0a || cp === 0x0d)) continue;
    if (REFUSED.test(char)) return false;
  }
  return true;
}

/**
 * Every kind of space: the 25 code points with the Unicode property White_Space, as an explicit list, so that the server, the browsers and the
 * engine of the phone app agree. All of them are one UTF-16 unit. The twin of `TextRules.isSpace`.
 */
const isSpace = (c: number): boolean =>
  (c >= 0x09 && c <= 0x0d) ||
  c === 0x20 ||
  c === 0x85 ||
  c === 0xa0 ||
  c === 0x1680 ||
  (c >= 0x2000 && c <= 0x200a) ||
  c === 0x2028 ||
  c === 0x2029 ||
  c === 0x202f ||
  c === 0x205f ||
  c === 0x3000;

/**
 * The text without the spaces at both ends, every kind of space, exactly as the server does it (`TextRules.strip`, proved by
 * `test-fixtures/text-spaces.json`). Not `trim()`: that differs from the server (U+0085, U+FEFF), and the length rules would too (B-057).
 */
export function stripSpaces(text: string): string {
  let from = 0;
  let to = text.length;
  while (from < to && isSpace(text.charCodeAt(from))) from++;
  while (to > from && isSpace(text.charCodeAt(to - 1))) to--;
  return text.slice(from, to);
}

/** What cannot be seen at the ends of a reason: every kind of space, and zero width space, joiners, word joiner and byte order mark. */
const isNothing = (c: number): boolean => isSpace(c) || (c >= 0x200b && c <= 0x200d) || c === 0x2060 || c === 0xfeff;

/** A reason as the server reads and stores it (B-055, B-057), the twin of `ReasonRules.clean`; proved by `test-fixtures/reason-rules.json`. */
export function cleanReason(text: string): string {
  let from = 0;
  let to = text.length;
  while (from < to && isNothing(text.charCodeAt(from))) from++;
  while (to > from && isNothing(text.charCodeAt(to - 1))) to--;
  return text.slice(from, to);
}

/** How many characters a person sees as typed (code points, as the server and the database count): an emoji is one (B-050). */
export const textLength = (text: string): number => Array.from(text).length;

/** Every line break as U+000A, as the server stores it. Before the length is counted. */
export const normaliseLineBreaks = (text: string): string => text.replace(/\r\n?/g, '\n');

/** True when the first character is a letter or a digit (BR-15). */
export function startsWithLetterOrDigit(text: string): boolean {
  return /^[\p{L}\p{Nd}]/u.test(text);
}
