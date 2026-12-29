import { cleanText, type TextLimits } from './cleanText';
import { z } from './zod';

/** The limits of the backend `ReasonRules`, in characters (code points): an emoji is one. */
export const REASON_LIMITS = { min: 5, max: 200, lineBreaks: false, reason: true } as const satisfies TextLimits;

/**
 * The one rule for a reason a person has to write (B-055, B-057): cancel a bill, a month, a charge or an expense, reject an expense, reverse a
 * payment, waive a late fee, withdraw a notice, open a complaint again, take something of a complaint away. The answer holds the cleaned reason,
 * exactly what the server stores. The twin of `ReasonRules`; both tests read `test-fixtures/reason-rules.json`.
 */
export const reasonSchema = z.object({ reason: cleanText(REASON_LIMITS) });
