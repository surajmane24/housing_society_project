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

/** True when the first character is a letter or a digit (BR-15). */
export function startsWithLetterOrDigit(text: string): boolean {
  return /^[\p{L}\p{Nd}]/u.test(text);
}
