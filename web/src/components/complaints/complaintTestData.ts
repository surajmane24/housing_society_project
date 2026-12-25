import type {
  HandlerComplaint,
  HandlerEntry,
  ResidentComplaint,
  ResidentComplaintItem,
  ResidentEntry,
} from '@hsp/shared/api';
import { ME } from '@/test/renderApp';

export const COMPLAINT_ID = '00000000-0000-4000-8000-0000000009a1';
export const MINE = '/api/v1/my-complaints';
export const MINE_URL = `${MINE}/${COMPLAINT_ID}`;
export const ALL = '/api/v1/complaints';
export const HANDLER_URL = `${ALL}/${COMPLAINT_ID}`;

export const resident = {
  ...ME,
  name: 'Ravi',
  roles: ['OWNER'],
  flatLabels: ['A-302'],
  permissions: ['PROFILE_OWN', 'MY_FLAT', 'COMPLAINTS_OWN'],
};
export const handler = {
  ...ME,
  roles: ['COMMITTEE_MEMBER'],
  permissions: ['PROFILE_OWN', 'PEOPLE_VIEW', 'COMPLAINTS_MANAGE'],
};
/** A committee member who lives here and may raise complaints too. */
export const both = { ...handler, permissions: [...handler.permissions, 'MY_FLAT', 'COMPLAINTS_OWN'] };

/** Every character of it has to appear as typed (AC-2.5). */
export const HOSTILE =
  '<b>Water</b> <img src=x onerror=alert(1)>\n**bold** [pay](http://example.test) https://example.test =1+1';

export const page = (items: unknown[], totalItems = items.length) => ({ items, page: 0, size: 20, totalItems });

/** The server sends `null` for what is absent. */
export const item = (over: Partial<ResidentComplaintItem> = {}): ResidentComplaintItem =>
  ({
    id: COMPLAINT_ID,
    number: 1042,
    category: 'WATER_PLUMBING',
    title: 'Water leaking in the kitchen',
    about: 'FLAT',
    flatLabel: 'A-302',
    place: null,
    status: 'OPEN',
    closedHow: null,
    raisedAt: '2026-12-20T06:30:00Z',
    lastUpdateAt: '2026-12-22T06:30:00Z',
    ...over,
  }) as ResidentComplaintItem;

const NOTHING = { comment: false, confirm: false, notSolved: false, withdraw: false, rate: false };

export const entry = (id: string, kind: ResidentEntry['kind'], over: Partial<ResidentEntry> = {}): ResidentEntry =>
  ({
    id,
    kind,
    at: '2026-12-20T06:30:00Z',
    by: 'YOU',
    text: null,
    textRemovedAt: null,
    photos: [],
    ...over,
  }) as ResidentEntry;

/** The part of a view that both people see. */
const common = {
  id: COMPLAINT_ID,
  number: 1042,
  category: 'WATER_PLUMBING',
  about: 'FLAT',
  flatId: 'f1',
  flatLabel: 'A-302',
  place: null,
  title: 'Water leaking in the kitchen',
  titleRemovedAt: null,
  description: 'It drips under the sink.\nSince Sunday.',
  descriptionRemovedAt: null,
  status: 'OPEN',
  closedHow: null,
  closedAt: null,
  raisedAt: '2026-12-20T06:30:00Z',
  lastUpdateAt: '2026-12-20T06:30:00Z',
  statusVersion: 4,
  reopenedTimes: 0,
  confirmUntil: null,
  photos: [],
  rating: null,
};

export const mine = (over: Omit<Partial<ResidentComplaint>, 'actions'> & { actions?: object } = {}) =>
  ({
    ...common,
    timeline: [entry('e1', 'RAISED')],
    ...over,
    actions: { ...NOTHING, ...(over.actions ?? { comment: true, withdraw: true }) },
  }) as ResidentComplaint;

/** Resolved by the committee: the question of AC-9.1 is open. */
export const resolved = (over: Parameters<typeof mine>[0] = {}) =>
  mine({
    status: 'RESOLVED',
    statusVersion: 6,
    confirmUntil: '2026-12-29T06:30:00Z',
    timeline: [
      entry('e1', 'RAISED'),
      entry('e2', 'STARTED', { by: 'COMMITTEE' }),
      entry('e3', 'RESOLVED', { by: 'COMMITTEE', at: '2026-12-22T06:30:00Z', text: 'The pipe was changed.' }),
    ],
    actions: { comment: true, confirm: true, notSolved: true },
    ...over,
  });

export const PEOPLE = {
  asha: { memberId: ME.memberId, name: 'Asha Patil' },
  vijay: { memberId: 'm-vijay', name: 'Vijay Rao' },
  ravi: { memberId: 'm-ravi', name: 'Ravi Shah' },
};

export const step = (id: string, kind: HandlerEntry['kind'], over: Partial<HandlerEntry> = {}): HandlerEntry =>
  ({
    id,
    kind,
    audience: 'ALL',
    at: '2026-12-20T06:30:00Z',
    actor: PEOPLE.asha,
    text: null,
    textRemovedAt: null,
    round: 1,
    oldCategory: null,
    newCategory: null,
    assignee: null,
    solveBy: null,
    targetMet: null,
    removedKind: null,
    refEntryId: null,
    reason: null,
    removedCount: null,
    photos: [],
    ...over,
  }) as HandlerEntry;

const NO_STEPS = {
  assign: false,
  workGivenTo: false,
  start: false,
  resolve: false,
  reopen: false,
  changeCategory: false,
  reply: false,
  note: true,
  remove: true,
};
export const OPEN_ACTIONS = {
  assign: true,
  workGivenTo: true,
  start: true,
  resolve: true,
  changeCategory: true,
  reply: true,
};

export const handled = (
  over: Omit<Partial<HandlerComplaint>, 'actions' | 'raiserActions'> & {
    actions?: object;
    raiserActions?: object | null;
  } = {},
) =>
  ({
    ...common,
    stateVersion: 7,
    raiser: { ...PEOPLE.ravi, flats: [{ label: 'A-302', relation: 'TENANT' }], mark: 'NONE' },
    assignee: null,
    wasAssignedTo: null,
    assignedBy: null,
    assignedAt: null,
    workGivenTo: null,
    answerBy: '2026-12-21T06:30:00Z',
    firstAnswerAt: null,
    answerMet: null,
    solveBy: '2026-12-24T06:30:00Z',
    pastTarget: false,
    isRaiser: false,
    commentCount: 0,
    noteCount: 0,
    timeline: [step('e1', 'RAISED', { actor: PEOPLE.ravi })],
    ...over,
    actions: { ...NO_STEPS, ...(over.actions ?? OPEN_ACTIONS) },
    raiserActions: over.raiserActions ? { ...NOTHING, ...over.raiserActions } : null,
  }) as HandlerComplaint;

/** A picture as the browser gives it; only its first bytes are read here. */
export const photoFile = (name = 'kitchen.jpg') =>
  new File([new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4, 5])], name, { type: 'image/jpeg' });
export const pdfFile = (name = 'bill.pdf') => new File(['%PDF-1.7\n%%EOF'], name, { type: 'application/pdf' });
