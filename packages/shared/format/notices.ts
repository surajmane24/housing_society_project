import type { Translate } from '../api/errors';
import type { components } from '../api/schema';

/** The marks of a notice in their fixed order (labels `notices.mark.<CODE>`): words, never only a colour (N-7). */
export type NoticeMark = 'URGENT' | 'PINNED' | 'NEW';

export const noticeMarks = (n: { urgent: boolean; pinned: boolean; isNew?: boolean }): NoticeMark[] => [
  ...(n.urgent ? (['URGENT'] as const) : []),
  ...(n.pinned ? (['PINNED'] as const) : []),
  ...(n.isNew ? (['NEW'] as const) : []),
];

/** "3 pictures", "1 PDF"; nothing for none. */
export function noticeFileCounts(pictures: number, pdfs: number, t: Translate): string[] {
  const text = (count: number, one: string, many: string) =>
    count > 0 ? [t(`notices.files.${count === 1 ? one : many}`, { count }) as string] : [];
  return [...text(pictures, 'picture', 'pictures'), ...text(pdfs, 'pdf', 'pdfs')];
}

/** "Read by 132 of 410 people · 96 of 120 flats (14 of them before the last update)" (AC-11.1, 11.3). For the committee only. */
export function readLine(s: components['schemas']['NoticeReadSummary'], t: Translate): string {
  const line = t('notices.reads.line', {
    read: s.read,
    readers: s.readers,
    flatsRead: s.flatsRead,
    flats: s.flats,
  }) as string;
  return s.readBeforeUpdate > 0 ? `${line} ${t('notices.reads.beforeUpdate', { count: s.readBeforeUpdate })}` : line;
}
