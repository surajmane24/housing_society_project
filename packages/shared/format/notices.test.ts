import { describe, expect, it } from 'vitest';
import { createI18n } from '../i18n';
import { noticeFileCounts, noticeMarks, readLine } from './notices';

const t = createI18n('en').t;

describe('notice texts (F-008)', () => {
  it('marks as words in a fixed order', () => {
    expect(noticeMarks({ urgent: true, pinned: true, isNew: true })).toEqual(['URGENT', 'PINNED', 'NEW']);
    expect(noticeMarks({ urgent: false, pinned: true })).toEqual(['PINNED']);
    expect(noticeMarks({ urgent: false, pinned: false, isNew: false })).toEqual([]);
  });

  it('counts pictures and PDFs, nothing for none', () => {
    expect(noticeFileCounts(0, 0, t)).toEqual([]);
    expect(noticeFileCounts(1, 1, t)).toEqual(['1 picture', '1 PDF']);
    expect(noticeFileCounts(3, 2, t)).toEqual(['3 pictures', '2 PDFs']);
  });

  it('the line of the read receipts, with those before the last update only when there are some (AC-11.1, 11.3)', () => {
    const s = { readers: 410, read: 132, readBeforeUpdate: 0, flats: 120, flatsRead: 96 };
    expect(readLine(s, t)).toBe('Read by 132 of 410 people · 96 of 120 flats');
    expect(readLine({ ...s, readBeforeUpdate: 14 }, t)).toBe(
      'Read by 132 of 410 people · 96 of 120 flats (14 of them before the last update)',
    );
  });
});
