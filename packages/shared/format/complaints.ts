import type { Translate } from '../api/errors';
import type { components } from '../api/schema';
import { formatDate, formatDateTime } from './date';

type S = components['schemas'];
type Resident = S['ResidentComplaintListItem'];

/** `C-1042`, the number as a person says it (Q23). */
export const complaintNumber = (number: number): string => `C-${number}`;

/**
 * "A-302", or "Common area (B wing lift)". The place is what a person typed, so it is never given to `t`. The details of a complaint also say that the place was
 * taken away, and when (B-074); a list says "Common area" only.
 */
export function complaintAbout(
  c: Pick<Resident, 'about' | 'flatLabel' | 'place'> & { placeRemovedAt?: string | null },
  t: Translate,
): string {
  if (c.about === 'FLAT') return c.flatLabel ?? '–';
  const area = t('complaints.commonArea') as string;
  const place = c.placeRemovedAt ? removedText(c.placeRemovedAt, t) : c.place;
  return place ? `${area} (${place})` : area;
}

/** The status as words; a closed complaint says how it was closed (AC-9.2, 9.4, 9.5). */
export const complaintStatusText = (c: Pick<Resident, 'status' | 'closedHow'>, t: Translate): string =>
  (c.closedHow ? t(`complaintClosed.${c.closedHow}`) : t(`complaintStatus.${c.status}`)) as string;

/** What the raiser reads in front of a line of the history: "You", "Committee" (never a name, AC-4.4) or "HSP". */
export const residentEntryBy = (e: Pick<S['ResidentEntry'], 'by'>, t: Translate): string =>
  t(`complaints.by.${e.by}`) as string;

/** What stands in the place of a text that was taken away (AC-11.2). */
export const removedText = (removedAt: string, t: Translate): string =>
  t('complaints.removedOn', { date: formatDate(removedAt) }) as string;

/** What stands in the place of a photo that is gone (AC-11.1, AC-15.5). */
export const photoGoneText = (state: S['ResidentPhoto']['state'], t: Translate): string =>
  t(state === 'EXPIRED' ? 'complaints.photo.expired' : 'complaints.photo.removed') as string;

/** One target time of the handler view with what became of it, always as words (AC-13.1). */
export interface TargetLine {
  at: string;
  state: 'RUNNING' | 'PAST' | 'MET' | 'MISSED' | 'ENDED';
}

type Targets = Pick<
  S['HandlerComplaintView'],
  'answerBy' | 'firstAnswerAt' | 'answerMet' | 'solveBy' | 'pastTarget' | 'status' | 'timeline'
>;

/** "Answer by": `answerMet` of the server is absent while the time runs, and when the complaint ended before it was over. */
export function answerTarget(c: Targets): TargetLine {
  const state = c.firstAnswerAt ? (c.answerMet ? 'MET' : 'MISSED') : c.answerMet === false ? 'PAST' : null;
  return { at: c.answerBy, state: state ?? (c.status === 'CLOSED' ? 'ENDED' : 'RUNNING') };
}

/** "Solve by" of the present round: the last "Resolved" says whether it was in time. */
export function solveTarget(c: Targets): TargetLine {
  if (c.status === 'OPEN' || c.status === 'IN_PROGRESS')
    return { at: c.solveBy, state: c.pastTarget ? 'PAST' : 'RUNNING' };
  const round = Math.max(...c.timeline.map((e) => e.round));
  const met = c.timeline.find((e) => e.kind === 'RESOLVED' && e.round === round)?.targetMet;
  return { at: c.solveBy, state: met === true ? 'MET' : met === false ? 'MISSED' : 'ENDED' };
}

/** "24-Dec-2026, 1:10 PM (met)"; nothing in brackets while the time runs. */
export function targetText(line: TargetLine, t: Translate): string {
  const at = formatDateTime(line.at);
  return line.state === 'RUNNING' || line.state === 'ENDED' ? at : `${at} (${t(`complaints.target.${line.state}`)})`;
}

/** "Average rating of the last 90 days: 4.2 (38 ratings)" or "No ratings yet" (AC-6.4, AC-12.6). */
export function ratingAverageText(
  f: Pick<S['HandlerComplaintFigures'], 'ratingAverage' | 'ratingCount'>,
  t: Translate,
) {
  if (f.ratingCount === 0 || typeof f.ratingAverage !== 'number') return t('complaints.figures.noRatings') as string;
  return t(f.ratingCount === 1 ? 'complaints.figures.averageOne' : 'complaints.figures.average', {
    average: f.ratingAverage.toFixed(1),
    ratings: f.ratingCount,
  }) as string;
}

type Entry = S['HandlerEntry'];

/** Who looks after a complaint, for handlers: the name, "Unassigned", or "Unassigned (was …)" (AC-7.5). */
export const assigneeText = (c: Pick<S['HandlerComplaintView'], 'assignee' | 'wasAssignedTo'>, t: Translate): string =>
  c.assignee?.name ??
  ((c.wasAssignedTo
    ? t('complaints.handler.unassignedWas', { name: c.wasAssignedTo })
    : t('complaints.handler.unassigned')) as string);

/** What happened, in the history that handlers read (AC-6.5). */
export function handlerEntryText(e: Entry, t: Translate): string {
  const text = (key: string, values = {}) => t(`complaints.history.${key}`, values) as string;
  switch (e.kind) {
    case 'ASSIGNED':
      return text('ASSIGNED', { name: e.assignee?.name ?? '–' });
    case 'CATEGORY_CHANGED':
      return e.oldCategory && e.newCategory
        ? text('categoryFromTo', {
            from: t(`complaintCategory.${e.oldCategory}`),
            to: t(`complaintCategory.${e.newCategory}`),
          })
        : text('CATEGORY_CHANGED');
    case 'TEXT_REMOVED':
      return text('TEXT_REMOVED', { what: e.removedKind ? t(`complaints.what.${e.removedKind}`) : '–' });
    case 'PHOTOS_EXPIRED':
      return text('PHOTOS_EXPIRED', { photos: e.removedCount ?? 0 });
    default:
      return text(e.kind);
  }
}

/** What HSP says about it: in time or late, the new target, the reason of a removal, and that only the committee sees it. */
export function handlerEntryFacts(e: Entry, t: Translate): string[] {
  const text = (key: string, values = {}) => t(`complaints.${key}`, values) as string;
  const reopened = e.kind === 'REOPENED_BY_RAISER' || e.kind === 'REOPENED_BY_HANDLER';
  return [
    ...(e.kind === 'RESOLVED' && typeof e.targetMet === 'boolean'
      ? [text(e.targetMet ? 'history.inTime' : 'history.late')]
      : []),
    ...(reopened && e.solveBy ? [text('history.newSolveBy', { time: formatDateTime(e.solveBy) })] : []),
    ...(e.reason ? [text('history.reason', { reason: e.reason })] : []),
    // a note says so itself
    ...(e.audience === 'HANDLERS' && e.kind !== 'NOTE' ? [text('handler.onlyCommittee')] : []),
  ];
}
