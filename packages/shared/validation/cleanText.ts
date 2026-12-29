import { cleanReason, isSafeText, normaliseLineBreaks, stripSpaces, textLength } from './text';
import { z } from './zod';

/** How long a text may be, in characters as a person sees them; `min` 0: it may be left out. */
export interface TextLimits {
  min: number;
  max: number;
  /** A text of one line is refused when it has a line break inside. */
  lineBreaks: boolean;
  /** Cleaned by the rule of every reason (`cleanReason`): invisible characters at the ends go too. */
  reason?: true;
}

/** What is wrong with a text that is already cleaned, as a message key; null when it is fine. */
export function textProblem(text: string, { min, max, lineBreaks }: TextLimits): string | null {
  if (text === '') return min > 0 ? 'validation.required' : null;
  if (!isSafeText(text, { allowLineBreaks: lineBreaks })) return 'validation.text';
  return textLength(text) < min || textLength(text) > max ? 'validation.size' : null;
}

/** A text of a person as the server reads and checks it: line breaks as LF, every kind of space at both ends removed, then the characters and the length. */
export const cleanText = (limits: TextLimits) =>
  z
    .string()
    .transform((typed) => (limits.reason ? cleanReason(typed) : stripSpaces(normaliseLineBreaks(typed))))
    .superRefine((text, ctx) => {
      const message = textProblem(text, limits);
      if (message) ctx.addIssue({ code: 'custom', message });
    });

/** Every wrong field with its first message key, for a form that makes the texts itself. A field inside another one is named with its last part. */
export function issueKeys(issues: readonly { path: PropertyKey[]; message: string }[]): Record<string, string> {
  const errors: Record<string, string> = {};
  for (const issue of issues) errors[String(issue.path[issue.path.length - 1])] ??= issue.message;
  return errors;
}
