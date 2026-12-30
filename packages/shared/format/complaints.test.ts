import { describe, expect, it } from 'vitest';
import type { components } from '../api/schema';
import { createI18n } from '../i18n';
import {
  answerTarget,
  complaintAbout,
  complaintNumber,
  complaintStatusText,
  photoGoneText,
  ratingAverageText,
  removedText,
  solveTarget,
  targetText,
} from './complaints';

const t = createI18n('en').t;
type View = components['schemas']['HandlerComplaintView'];

describe('words of a complaint (F-009)', () => {
  it('number, "About" and status', () => {
    expect(complaintNumber(1042)).toBe('C-1042');
    expect(complaintAbout({ about: 'FLAT', flatLabel: 'A-302' }, t)).toBe('A-302');
    expect(complaintAbout({ about: 'COMMON_AREA', place: 'B wing {{lift}} $t(app.name)' }, t)).toBe(
      'Common area (B wing {{lift}} $t(app.name))',
    );
    expect(complaintAbout({ about: 'COMMON_AREA', place: null as never }, t)).toBe('Common area');
    // B-074: the details say that it was taken away; a list does not have the time and says "Common area"
    expect(complaintAbout({ about: 'COMMON_AREA', placeRemovedAt: '2026-12-21T06:30:00Z' }, t)).toBe(
      'Common area (Removed by the committee on 21-Dec-2026)',
    );
    expect(complaintStatusText({ status: 'IN_PROGRESS' }, t)).toBe('In progress');
    expect(complaintStatusText({ status: 'CLOSED', closedHow: 'CONFIRMED' }, t)).toBe(
      'Closed (confirmed by the resident)',
    );
    expect(complaintStatusText({ status: 'CLOSED', closedHow: 'AUTO' }, t)).toBe('Closed (closed automatically)');
    expect(complaintStatusText({ status: 'CLOSED', closedHow: 'WITHDRAWN' }, t)).toBe(
      'Closed (withdrawn by the resident)',
    );
  });

  it('what stands in the place of something that is gone (AC-11.1, AC-11.2, AC-15.5)', () => {
    expect(removedText('2026-12-20T20:00:00Z', t)).toBe('Removed by the committee on 21-Dec-2026');
    expect(photoGoneText('REMOVED', t)).toBe('Photo removed');
    expect(photoGoneText('EXPIRED', t)).toBe('Photo deleted 12 months after closing');
  });

  it('the average with one decimal, or "No ratings yet" (AC-6.4)', () => {
    expect(ratingAverageText({ ratingAverage: 4.2, ratingCount: 38 }, t)).toBe(
      'Average rating of the last 90 days: 4.2 (38 ratings)',
    );
    expect(ratingAverageText({ ratingAverage: 5, ratingCount: 1 }, t)).toBe(
      'Average rating of the last 90 days: 5.0 (1 rating)',
    );
    expect(ratingAverageText({ ratingAverage: null as never, ratingCount: 0 }, t)).toBe('No ratings yet');
  });
});

describe('target times, always as words (AC-13.1)', () => {
  const base = {
    answerBy: '2026-12-21T06:30:00Z',
    solveBy: '2026-12-24T06:30:00Z',
    pastTarget: false,
    status: 'OPEN',
    timeline: [{ kind: 'RAISED', round: 1 }],
  } as unknown as View;
  const resolved = (round: number, targetMet: boolean) => ({ kind: 'RESOLVED', round, targetMet }) as never;

  it('"Answer by": running, past, met, missed, ended without an answer', () => {
    const at = '2026-12-20T06:30:00Z';
    expect(answerTarget(base).state).toBe('RUNNING');
    expect(answerTarget({ ...base, answerMet: false }).state).toBe('PAST');
    expect(answerTarget({ ...base, firstAnswerAt: at, answerMet: true }).state).toBe('MET');
    expect(answerTarget({ ...base, firstAnswerAt: at, answerMet: false }).state).toBe('MISSED');
    expect(answerTarget({ ...base, status: 'CLOSED' }).state).toBe('ENDED');
  });

  it('"Solve by" is about the present round', () => {
    expect(solveTarget(base).state).toBe('RUNNING');
    expect(solveTarget({ ...base, pastTarget: true }).state).toBe('PAST');
    const timeline = [resolved(1, false), resolved(2, true)];
    expect(solveTarget({ ...base, status: 'IN_PROGRESS', timeline }).state).toBe('RUNNING');
    expect(solveTarget({ ...base, status: 'RESOLVED', timeline }).state).toBe('MET');
    expect(solveTarget({ ...base, status: 'CLOSED', timeline: [resolved(1, false)] }).state).toBe('MISSED');
    expect(solveTarget({ ...base, status: 'CLOSED' }).state).toBe('ENDED');
  });

  it('is written with the word behind the time', () => {
    expect(targetText(solveTarget({ ...base, pastTarget: true }), t)).toBe('24-Dec-2026, 12:00 PM (Past target)');
    expect(targetText(solveTarget(base), t)).toBe('24-Dec-2026, 12:00 PM');
    expect(targetText({ at: base.solveBy, state: 'MET' }, t)).toBe('24-Dec-2026, 12:00 PM (met)');
  });
});
