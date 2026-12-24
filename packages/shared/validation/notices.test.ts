import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { NOTICE_CATEGORIES } from '../constants';
import {
  checkNotice,
  noticeDayLimits,
  noticeFormSchema,
  noticeSearch,
  noticeSearchSchema,
  withdrawReasonSchema,
  type NoticeFormValues,
} from './notices';

interface Case {
  value: string;
  repeat?: number;
  key: string | null;
  note: string;
}
// The same file as the Java test NoticeRulesTest: the apps refuse exactly what the server refuses
const data = JSON.parse(readFileSync(new URL('../test-fixtures/notice-rules.json', import.meta.url), 'utf8')) as {
  today: string;
  cases: (Case & { field: keyof NoticeFormValues })[];
  reasons: Case[];
  searches: Case[];
};
const valueOf = (c: Case) => c.value.repeat(c.repeat ?? 1);
const good: NoticeFormValues = { title: 'Water supply', category: 'GENERAL', text: 'No water', showUntil: '' };

type Result = {
  success: boolean;
  error?: { issues: { path: PropertyKey[]; message: string }[] };
};
const problems = (r: Result) =>
  r.success ? [] : r.error!.issues.map((i) => `${i.path.map(String).join('.')}:${i.message}`);

describe('noticeFormSchema (F-008 AC-2.3, 2.4, the same answers as the backend)', () => {
  const schema = noticeFormSchema(data.today);

  it.each(data.cases)('$field: $note', (c) => {
    expect(problems(schema.safeParse({ ...good, [c.field]: valueOf(c) }))).toEqual(
      c.key ? [`${c.field}:${c.key}`] : [],
    );
  });

  it('names every wrong field at once', () => {
    expect(problems(schema.safeParse({ title: 'ab', category: '', text: 'a\tb', showUntil: '2020-01-01' }))).toEqual([
      'title:validation.size',
      'category:validation.required',
      'text:validation.text',
      'showUntil:validation.dateRange',
    ]);
  });

  it('gives what the server stores, and changes nothing else', () => {
    const typed = {
      title: '\u00a0 <b>Lift</b>  =1+1\u3000',
      category: 'NEWS',
      text: '\r\n **bold**\r\n\rnext\u00a0line  \n',
    };
    expect(schema.parse({ ...typed, showUntil: '' })).toEqual({
      title: '<b>Lift</b>  =1+1',
      category: 'NEWS',
      text: '**bold**\n\nnext\u00a0line',
      showUntil: '',
    });
  });

  it('an old last day that nobody touched is no error, another old day is (R-9)', () => {
    const saved = noticeFormSchema(data.today, '2026-12-01');
    expect(saved.safeParse({ ...good, showUntil: '2026-12-01' }).success).toBe(true);
    expect(problems(saved.safeParse({ ...good, showUntil: '2026-12-02' }))).toEqual(['showUntil:validation.dateRange']);
  });

  it('refuses a day that is no date', () => {
    expect(problems(schema.safeParse({ ...good, showUntil: '26-12-2026' }))).toEqual(['showUntil:validation.invalid']);
  });

  it('365 days ahead, also over a leap day', () => {
    expect(noticeDayLimits('2027-12-24')).toEqual({ min: '2027-12-24', max: '2028-12-23' });
  });

  it('knows the 9 categories', () => {
    expect(NOTICE_CATEGORIES).toHaveLength(9);
  });
});

describe('withdrawReasonSchema (AC-6.4) and noticeSearchSchema (AC-7.2)', () => {
  it.each(data.reasons)('reason: $note', (c) => {
    expect(problems(withdrawReasonSchema.safeParse({ reason: valueOf(c) }))).toEqual(c.key ? [`reason:${c.key}`] : []);
  });
  it.each(data.searches)('search: $note', (c) => {
    expect(problems(noticeSearchSchema.safeParse(valueOf(c)))).toEqual(c.key ? [`:${c.key}`] : []);
  });
  it('the search text is sent without the spaces at its ends', () => {
    expect(noticeSearchSchema.parse('\u00a0100% \u3000')).toBe('100%');
  });
});

describe('noticeSearch and checkNotice, what the screens use', () => {
  it('gives the text to send, an empty text for no search, null while it cannot be searched for', () => {
    expect(noticeSearch(' water\u3000')).toBe('water');
    expect(noticeSearch('  ')).toBe('');
    expect(noticeSearch('w')).toBeNull();
    expect(noticeSearch('wa\u200bter')).toBeNull();
  });

  it('gives the clean values, or every wrong field at once (AC-2.3)', () => {
    expect(checkNotice({ ...good, title: ' <b>Hi</b> ', text: 'a\r\nb', showUntil: '' }, data.today)).toEqual({
      value: { ...good, title: '<b>Hi</b>', text: 'a\nb', showUntil: '' },
      errors: null,
    });
    expect(checkNotice({ title: 'ab', category: '', text: '', showUntil: '2020-01-01' }, data.today).errors).toEqual({
      title: 'validation.size',
      category: 'validation.required',
      text: 'validation.required',
      showUntil: 'validation.dateRange',
    });
    expect(checkNotice({ ...good, showUntil: '2020-01-01' }, data.today, '2020-01-01').errors).toBeNull();
  });
});
