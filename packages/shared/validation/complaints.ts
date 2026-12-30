import { COMPLAINT_CATEGORIES } from '../constants';
import { cleanText, issueKeys, textProblem, type TextLimits } from './cleanText';
import { DOCUMENT_FILE_LIMITS, type FileLimits } from './files';
import { REASON_LIMITS } from './reason';
import { stripSpaces } from './text';
import { z } from './zod';

/** Every free text of a complaint with its length, the twin of `ComplaintRules.Text` of the backend (BR-7, BR-9). */
export const COMPLAINT_TEXTS = {
  title: { min: 3, max: 120, lineBreaks: false },
  description: { min: 10, max: 2000, lineBreaks: true },
  place: { min: 0, max: 80, lineBreaks: false },
  comment: { min: 1, max: 1000, lineBreaks: true },
  resolutionNote: { min: 5, max: 1000, lineBreaks: true },
  notSolvedReason: { min: 5, max: 500, lineBreaks: false, reason: true },
  reopenReason: REASON_LIMITS,
  withdrawReason: { min: 0, max: 200, lineBreaks: false, reason: true },
  removalReason: REASON_LIMITS,
  workGivenTo: { min: 0, max: 80, lineBreaks: false },
  ratingText: { min: 0, max: 500, lineBreaks: true },
} as const satisfies Record<string, TextLimits>;
export type ComplaintText = keyof typeof COMPLAINT_TEXTS;

const SEARCH: TextLimits = { min: 2, max: 100, lineBreaks: false };
export const COMPLAINT_SEARCH_MAX = SEARCH.max;

/** Pictures only, never a PDF (AC-3.3, B-065): up to three on a complaint. */
export const PHOTO_FILE_LIMITS: FileLimits = { ...DOCUMENT_FILE_LIMITS, kinds: ['JPEG', 'PNG'], maxFiles: 3 };
/** Up to two on a comment or an internal note (AC-10.2). */
export const COMMENT_PHOTO_LIMITS: FileLimits = { ...PHOTO_FILE_LIMITS, maxFiles: 2 };

/** What the person typed, cleaned, or the message key of what is wrong with it. */
export function checkComplaintText(
  rule: ComplaintText,
  typed: string,
): { value: string; error: null } | { value: null; error: string } {
  const parsed = cleanText(COMPLAINT_TEXTS[rule]).safeParse(typed);
  return parsed.success
    ? { value: parsed.data, error: null }
    : { value: null, error: parsed.error.issues[0]?.message ?? 'validation.invalid' };
}

/** The one text of a step ("not solved", withdraw, resolve, reopen, take away) as the form `{ reason }` of a dialog. */
export const complaintReasonSchema = (rule: ComplaintText) => z.object({ reason: cleanText(COMPLAINT_TEXTS[rule]) });

const choiceProblem = (value: string, values: readonly string[]): string | null =>
  value === '' ? 'validation.required' : values.includes(value) ? null : 'validation.invalid';

/** The form as typed; an empty text = nothing chosen. */
export type ComplaintFormValues = Record<'category' | 'about' | 'flatId' | 'place' | 'title' | 'description', string>;

/**
 * The form of a complaint (AC-2.4), the rules of `ComplaintRules.validate`: what to send, or every wrong field at once with its message key. The texts
 * are plain text and stay as typed (AC-2.5). Whether the flat is one of the person's own is decided by the server.
 */
export function checkComplaint(form: ComplaintFormValues): {
  value:
    | (Pick<ComplaintFormValues, 'category' | 'about' | 'title' | 'description'> & { flatId?: string; place?: string })
    | null;
  errors: Record<string, string>;
} {
  const { category, about, flatId } = form;
  const title = checkComplaintText('title', form.title);
  const description = checkComplaintText('description', form.description);
  const place = checkComplaintText('place', form.place);
  const flatWrong = (about === 'FLAT' && flatId === '') || (about === 'COMMON_AREA' && flatId !== '');
  const found: [string, string | null][] = [
    ['category', choiceProblem(category, COMPLAINT_CATEGORIES)],
    ['about', choiceProblem(about, ['FLAT', 'COMMON_AREA'])],
    ['flatId', flatWrong ? 'validation.complaint.flat' : null],
    ['place', about === 'FLAT' && place.value !== '' ? 'validation.invalid' : place.error],
    ['title', title.error],
    ['description', description.error],
  ];
  const errors = Object.fromEntries(found.filter((f): f is [string, string] => f[1] !== null));
  if (title.value === null || description.value === null || Object.keys(errors).length > 0)
    return { value: null, errors };
  return {
    value: {
      category,
      about,
      title: title.value,
      description: description.value,
      ...(flatId ? { flatId } : {}),
      ...(place.value ? { place: place.value } : {}),
    },
    errors,
  };
}

/** The stars (1 to 5) and the text of a rating (AC-12.1). */
export const ratingSchema = z.object({
  stars: z.number().superRefine((stars, ctx) => {
    if (stars === 0) ctx.addIssue({ code: 'custom', message: 'validation.required' });
    else if (stars < 1 || stars > 5) ctx.addIssue({ code: 'custom', message: 'validation.range' });
    else if (!Number.isInteger(stars)) ctx.addIssue({ code: 'custom', message: 'validation.invalid' });
  }),
  text: cleanText(COMPLAINT_TEXTS.ratingText),
});

/** A rating as the person left it: nothing chosen and nothing typed = no rating (only while confirming), otherwise the stars are needed. */
export function checkRating(
  form: { stars: number; text: string },
  mayBeLeftOut: boolean,
): { value: { stars: number; text?: string } | null; errors: null } | { value: null; errors: Record<string, string> } {
  if (mayBeLeftOut && form.stars === 0 && stripSpaces(form.text) === '') return { value: null, errors: null };
  const parsed = ratingSchema.safeParse(form);
  if (!parsed.success) return { value: null, errors: issueKeys(parsed.error.issues) };
  const { stars, text } = parsed.data;
  return { value: { stars, ...(text ? { text } : {}) }, errors: null };
}

/** The search text to send: the text when it can be searched for, `''` for an empty box, null while it is too short or cannot be used (AC-4.2, AC-6.3). */
export function complaintSearch(typed: string): string | null {
  const text = stripSpaces(typed);
  return text === '' || textProblem(text, SEARCH) === null ? text : null;
}
