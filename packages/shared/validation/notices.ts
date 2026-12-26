import { NOTICE_CATEGORIES } from '../constants';
import { cleanText, issueKeys, textProblem } from './cleanText';
import { DOCUMENT_FILE_LIMITS, type FileLimits } from './files';
import { stripSpaces } from './text';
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
    title: cleanText({ min: NOTICE_LIMITS.titleMin, max: NOTICE_LIMITS.titleMax, lineBreaks: false }),
    category: z.string().superRefine((category, ctx) => {
      if (category === '') ctx.addIssue({ code: 'custom', message: 'validation.required' });
      else if (!(NOTICE_CATEGORIES as readonly string[]).includes(category))
        ctx.addIssue({ code: 'custom', message: 'validation.invalid' });
    }),
    text: cleanText({ min: NOTICE_LIMITS.textMin, max: NOTICE_LIMITS.textMax, lineBreaks: true }),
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
export const withdrawReasonSchema = z.object({
  reason: cleanText({ min: NOTICE_LIMITS.reasonMin, max: NOTICE_LIMITS.reasonMax, lineBreaks: false }),
});

/** The search box (AC-7.2): an empty text = no search; `%`, `_` and `\` are letters like any other. */
export const noticeSearchSchema = z
  .string()
  .transform(stripSpaces)
  .superRefine((text, ctx) => {
    const { searchMin: min, searchMax: max } = NOTICE_LIMITS;
    const message = text === '' ? null : textProblem(text, { min, max, lineBreaks: false });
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
  return { value: null, errors: issueKeys(parsed.error.issues) };
}
