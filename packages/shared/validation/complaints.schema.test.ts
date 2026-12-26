import { describe, expect, it } from 'vitest';
import { COMPLAINT_CATEGORIES } from '../constants';
import {
  checkComplaint,
  checkComplaintText,
  checkRating,
  COMMENT_PHOTO_LIMITS,
  COMPLAINT_TEXTS,
  complaintReasonSchema,
  complaintSearch,
  PHOTO_FILE_LIMITS,
  type ComplaintFormValues,
  type ComplaintText,
} from './complaints';

// The same cases as the Java test ComplaintRulesTest: the apps refuse exactly what the server refuses
const EMOJI = '\u{1F600}';
const TITLE = 'Water leaking';
const TEXT = 'It drips since morning.';
const good: ComplaintFormValues = {
  category: 'LIFT',
  about: 'COMMON_AREA',
  flatId: '',
  place: '',
  title: TITLE,
  description: TEXT,
};
const errors = (form: Partial<ComplaintFormValues>) =>
  Object.entries(checkComplaint({ ...good, ...form }).errors).map(([field, key]) => `${field} ${key}`);
const flat = { about: 'FLAT', flatId: 'f1' };

describe('checkComplaint (F-009 AC-2.4, the same answers as the backend)', () => {
  it('accepts a valid form of each kind and sends only what belongs to it', () => {
    expect(checkComplaint({ ...good, ...flat }).value).toEqual({
      category: 'LIFT',
      about: 'FLAT',
      flatId: 'f1',
      title: TITLE,
      description: TEXT,
    });
    expect(errors({ ...flat, place: ' \u00a0 ' })).toEqual([]);
    expect(checkComplaint({ ...good, place: 'B wing lift, 3rd floor' }).value).toEqual({
      category: 'LIFT',
      about: 'COMMON_AREA',
      place: 'B wing lift, 3rd floor',
      title: TITLE,
      description: TEXT,
    });
    expect(errors({})).toEqual([]);
    for (const category of COMPLAINT_CATEGORIES) expect(errors({ category })).toEqual([]);
  });

  it('names every wrong field at once', () => {
    expect(errors({ category: '', about: '', place: 'x'.repeat(81), title: ' ', description: '' })).toEqual([
      'category validation.required',
      'about validation.required',
      'place validation.size',
      'title validation.required',
      'description validation.required',
    ]);
    expect(errors({ category: 'BILLS', about: 'FLAT', title: 'ab', description: 'short' })).toEqual([
      'category validation.invalid',
      'flatId validation.complaint.flat',
      'title validation.size',
      'description validation.size',
    ]);
    expect(errors({ category: 'lift', about: 'GARDEN' })).toEqual([
      'category validation.invalid',
      'about validation.invalid',
    ]);
  });

  it('a flat and a common area exclude each other', () => {
    expect(errors({ flatId: 'f1' })).toEqual(['flatId validation.complaint.flat']);
    expect(errors({ ...flat, place: 'Kitchen' })).toEqual(['place validation.invalid']);
  });

  it.each([
    '<script>alert(1)</script>',
    '<img src=x onerror=alert(1)>',
    '**bold** text',
    '[pay here](http://example.test)',
    '=1+1 and more',
  ])('keeps %s as typed (AC-2.5)', (typed) => {
    expect(checkComplaint({ ...good, place: typed, title: typed, description: typed }).value).toMatchObject({
      place: typed,
      title: typed,
      description: typed,
    });
  });

  it('takes the spaces at the ends away and makes every line break one', () => {
    const typed = {
      place: '\u2007Gate ',
      title: '\u00a0Lift stops\u202f',
      description: '\r\nFirst line\r\nsecond\rthird \u3000',
    };
    expect(checkComplaint({ ...good, ...typed }).value).toMatchObject({
      place: 'Gate',
      title: 'Lift stops',
      description: 'First line\nsecond\nthird',
    });
  });

  it('allows line breaks in the description only', () => {
    expect(errors({ place: 'Gate\n2', title: 'Lift\nstops', description: 'First line\nsecond line' })).toEqual([
      'place validation.text',
      'title validation.text',
    ]);
  });
});

const rules = Object.keys(COMPLAINT_TEXTS) as ComplaintText[];
const problem = (rule: ComplaintText, typed: string) => checkComplaintText(rule, typed).error;

describe('every free text of a complaint', () => {
  it.each(['\u0000', '\u0007', '\t', '\u200b', '\u202e', '\ufeff', '\u2028', '\ud800'])(
    'refuses the control or format character %j everywhere',
    (bad) => {
      for (const rule of rules) expect([rule, problem(rule, `Water${bad}leaking`)]).toEqual([rule, 'validation.text']);
    },
  );

  // written out, not read from the code; an emoji is one character
  it.each<[ComplaintText, number, number]>([
    ['title', 3, 120],
    ['description', 10, 2000],
    ['place', 0, 80],
    ['comment', 1, 1000],
    ['resolutionNote', 5, 1000],
    ['notSolvedReason', 5, 500],
    ['reopenReason', 5, 200],
    ['withdrawReason', 0, 200],
    ['removalReason', 5, 200],
    ['workGivenTo', 0, 80],
    ['ratingText', 0, 500],
  ])('%s has %i to %i characters', (rule, min, max) => {
    expect(problem(rule, ' \u00a0\n')).toBe(min === 0 ? null : 'validation.required');
    const shortest = EMOJI.repeat(Math.max(min, 1));
    expect(checkComplaintText(rule, ` ${shortest} `).value).toBe(shortest);
    expect(problem(rule, EMOJI.repeat(max))).toBeNull();
    if (min > 1) expect(problem(rule, ` ${'x'.repeat(min - 1)}      `)).toBe('validation.size');
    expect(problem(rule, EMOJI.repeat(max + 1))).toBe('validation.size');
    expect(complaintReasonSchema(rule).safeParse({ reason: EMOJI.repeat(max + 1) }).success).toBe(false);
  });

  it('a line break is allowed in four texts only', () => {
    expect(rules).toHaveLength(11);
    const allowed = rules.filter(
      (rule) => checkComplaintText(rule, 'First line\r\nsecond').value === 'First line\nsecond',
    );
    expect(allowed).toEqual(['description', 'comment', 'resolutionNote', 'ratingText']);
  });
});

describe('rating, search and photos', () => {
  it('a rating needs 1 to 5 whole stars; it may be left out only while confirming (AC-9.2, AC-12.1)', () => {
    expect(checkRating({ stars: 4, text: ' good\r\nwork ' }, false).value).toEqual({ stars: 4, text: 'good\nwork' });
    expect(checkRating({ stars: 1, text: '  ' }, true).value).toEqual({ stars: 1 });
    expect(checkRating({ stars: 0, text: ' ' }, true)).toEqual({ value: null, errors: null });
    expect(checkRating({ stars: 0, text: ' ' }, false).errors).toEqual({ stars: 'validation.required' });
    expect(checkRating({ stars: 0, text: 'only words' }, true).errors).toEqual({ stars: 'validation.required' });
    for (const stars of [-1, 6, 1e2])
      expect(checkRating({ stars, text: '' }, false).errors).toEqual({ stars: 'validation.range' });
    expect(checkRating({ stars: 2.5, text: 'a\tb' }, false).errors).toEqual({
      stars: 'validation.invalid',
      text: 'validation.text',
    });
  });

  it('a search text has 2 to 100 characters, %, _ and \\ are taken as typed', () => {
    expect(complaintSearch('  ')).toBe('');
    expect(complaintSearch('a')).toBeNull();
    expect(complaintSearch(' 1_%\\ ')).toBe('1_%\\');
    expect(complaintSearch('x'.repeat(100))).toHaveLength(100);
    expect(complaintSearch('x'.repeat(101))).toBeNull();
    expect(complaintSearch('a\u202eb')).toBeNull();
  });

  it('only pictures can be attached: three to a complaint, two to a comment (AC-3.1, AC-3.3, AC-10.2)', () => {
    expect(PHOTO_FILE_LIMITS).toMatchObject({ kinds: ['JPEG', 'PNG'], maxFiles: 3 });
    expect(COMMENT_PHOTO_LIMITS).toMatchObject({ kinds: ['JPEG', 'PNG'], maxFiles: 2 });
  });
});
