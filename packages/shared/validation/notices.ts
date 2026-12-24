import { NOTICE_CATEGORIES } from '../constants';
import { DOCUMENT_FILE_LIMITS, type FileLimits } from './files';
import { isSafeText, normaliseLineBreaks, stripSpaces, textLength } from './text';
import { z } from './zod';

/** The limits of the backend `NoticeRules` and `NoticeForm`; lengths in characters (code points), so an emoji is one. */
export const NOTICE_LIMITS = {
  titleMin: 3,
  titleMax: 120,
  textMin: 3,
  textMax: 5000,
  reasonMin: 5,
  reasonMax: 200,
  searchMin: 2,
  searchMax: 100,
  maxDaysAhead: 365,
} as const;

/** BR-9, the backend `NoticeFiles.FILES`. */
export const NOTICE_FILE_LIMITS: FileLimits = DOCUMENT_FILE_LIMITS;

function textProblem(text: string, min: number, max: number, allowLineBreaks: boolean): string | null {
  if (text === '') return 'validation.required';
  if (!isSafeText(text, { allowLineBreaks })) return 'validation.text';
  return textLength(text) < min || textLength(text) > max ? 'validation.size' : null;
}

/** A text of a notice as the server reads and checks it: line breaks as LF, every kind of space at both ends removed, then the length. */
const cleanText = (min: number, max: number, allowLineBreaks: boolean) =>
  z
    .string()
    .transform((typed) => stripSpaces(normaliseLineBreaks(typed)))
    .superRefine((text, ctx) => {
      const message = textProblem(text, min, max, allowLineBreaks);
      if (message) ctx.addIssue({ code: 'custom', message });
    });

/** One line: a CR stays a CR, so it is refused like on the server. */
const cleanLine = (min: number, max: number) =>
  z
    .string()
    .transform(stripSpaces)
    .superRefine((text, ctx) => {
      const message = textProblem(text, min, max, false);
      if (message) ctx.addIssue({ code: 'custom', message });
    });

/** The first and the last day "Show until" may have on `today` (BR-10). */
export function noticeDayLimits(today: string): { min: string; max: string } {
  const last = new Date(`${today}T00:00:00Z`);
  last.setUTCDate(last.getUTCDate() + NOTICE_LIMITS.maxDaysAhead);
  return { min: today, max: last.toISOString().slice(0, 10) };
}

/**
 * The form of a notice (AC-2.3): the same rules as the backend `NoticeRules`, proved by `test-fixtures/notice-rules.json`, which both tests
 * read. Every wrong field at once; the result is what the server would store. HTML, Markdown and a leading `=` are plain text (AC-2.4).
 *
 * @param today   the day in India (`todayIst()`)
 * @param savedDay "Show until" as it is saved now: a day that nobody touched is not checked (R-9). Leave it out when the notice is published.
 */
export const noticeFormSchema = (today: string, savedDay = '') =>
  z.object({
    title: cleanLine(NOTICE_LIMITS.titleMin, NOTICE_LIMITS.titleMax),
    category: z.string().superRefine((category, ctx) => {
      if (category === '') ctx.addIssue({ code: 'custom', message: 'validation.required' });
      else if (!(NOTICE_CATEGORIES as readonly string[]).includes(category))
        ctx.addIssue({ code: 'custom', message: 'validation.invalid' });
    }),
    text: cleanText(NOTICE_LIMITS.textMin, NOTICE_LIMITS.textMax, true),
    showUntil: z.string().superRefine((day, ctx) => {
      if (day === '' || day === savedDay) return;
      const { min, max } = noticeDayLimits(today);
      if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) ctx.addIssue({ code: 'custom', message: 'validation.invalid' });
      else if (day < min || day > max) ctx.addIssue({ code: 'custom', message: 'validation.dateRange' });
    }),
  });

/** The form of a notice as typed (S-53); an empty text = nothing chosen. */
export type NoticeFormValues = z.input<ReturnType<typeof noticeFormSchema>>;

/** The reason of a withdrawal: 5 to 200 characters after every kind of space at both ends is removed (AC-6.4, B-057). */
export const withdrawReasonSchema = z.object({ reason: cleanLine(NOTICE_LIMITS.reasonMin, NOTICE_LIMITS.reasonMax) });

/** The search box (AC-7.2): an empty text = no search; `%`, `_` and `\` are letters like any other. */
export const noticeSearchSchema = z
  .string()
  .transform(stripSpaces)
  .superRefine((text, ctx) => {
    const message = text === '' ? null : textProblem(text, NOTICE_LIMITS.searchMin, NOTICE_LIMITS.searchMax, false);
    if (message) ctx.addIssue({ code: 'custom', message });
  });

/** The search text to send: the text when it can be searched for, `''` for an empty box, null while it is too short or cannot be used (AC-7.2, 8.2). */
export function noticeSearch(text: string): string | null {
  const parsed = noticeSearchSchema.safeParse(text);
  return parsed.success ? parsed.data : null;
}

/** The form checked: the clean values to send, or every wrong field with its message key (AC-2.3). */
export function checkNotice(
  form: NoticeFormValues,
  today: string,
  savedDay = '',
):
  | { value: z.output<ReturnType<typeof noticeFormSchema>>; errors: null }
  | { value: null; errors: Record<string, string> } {
  const parsed = noticeFormSchema(today, savedDay).safeParse(form);
  if (parsed.success) return { value: parsed.data, errors: null };
  const errors: Record<string, string> = {};
  for (const issue of parsed.error.issues) errors[String(issue.path[0])] ??= issue.message;
  return { value: null, errors };
}
