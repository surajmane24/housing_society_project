import type { NoticeDetails, NoticeFeedItem, NoticeManageView } from '@hsp/shared/api';
import { ME } from '@/test/renderApp';

export const NOTICE_ID = '00000000-0000-4000-8000-0000000008a1';
export const NOTICE_URL = `/api/v1/notices/${NOTICE_ID}`;
export const manager = {
  ...ME,
  permissions: ['PROFILE_OWN', 'NOTICES_VIEW', 'NOTICES_VIEW_WITHOUT_FLAT', 'NOTICES_MANAGE', 'NOTICE_READS_VIEW'],
};
export const owner = { ...ME, name: 'Ravi', roles: ['OWNER'], permissions: ['PROFILE_OWN', 'NOTICES_VIEW'] };
/** Reads like a resident: no list of all notices, no numbers of readers (BR-3). */
export const treasurer = {
  ...ME,
  roles: ['TREASURER'],
  permissions: ['PROFILE_OWN', 'NOTICES_VIEW', 'NOTICES_VIEW_WITHOUT_FLAT'],
};
/** Every character of it has to appear as typed (AC-9.2). */
export const HOSTILE =
  '<b>Water</b> <img src=x onerror=alert(1)>\n**bold** [pay](http://example.test) https://example.test =1+1';

export const feedItem = (over: Partial<NoticeFeedItem> = {}): NoticeFeedItem => ({
  type: 'NOTICE',
  id: NOTICE_ID,
  title: 'Water supply shut on 26 December',
  category: 'WATER_ELECTRICITY',
  publishedAt: '2026-12-24T13:10:00Z',
  textStart: 'The tank will be cleaned on Saturday.',
  urgent: false,
  pinned: false,
  isNew: false,
  pictures: 0,
  pdfs: 0,
  ...over,
});

export const page = (items: unknown[], totalItems = items.length) => ({ items, page: 0, size: 20, totalItems });

/** A picture and a PDF of a notice. */
export const FILES = [
  { id: 'f1', kind: 'JPEG', position: 1, sizeBytes: 10, width: 4, height: 3 },
  { id: 'f2', kind: 'PDF', position: 2, sizeBytes: 10 },
] as NoticeDetails['files'];

/** What a reader gets: the server sends `null` for what is absent. */
export const notice = (over: Partial<NoticeDetails> = {}): NoticeDetails =>
  ({
    id: NOTICE_ID,
    title: 'Water supply shut on 26 December',
    category: 'WATER_ELECTRICITY',
    text: 'The tank will be cleaned on Saturday.\nPlease store water.',
    publishedAt: '2026-12-24T13:10:00Z',
    updatedAt: null,
    urgent: false,
    pinned: false,
    files: [],
    manage: null,
    ...over,
  }) as NoticeDetails;

const NONE = {
  change: false,
  publish: false,
  delete: false,
  pin: false,
  unpin: false,
  withdraw: false,
  addFiles: false,
  removeFiles: false,
};
const by = { memberId: ME.memberId, name: 'Asha Patil' };

/** The part only a manager gets, with the actions the server allows in this state. */
export const manage = (state: NoticeManageView['state'], over: Partial<NoticeManageView> = {}): NoticeManageView =>
  ({
    version: 4,
    state,
    showUntil: null,
    createdBy: by,
    createdAt: '2026-12-24T12:40:00Z',
    publishedBy: state === 'DRAFT' ? null : by,
    changedBy: null,
    changedAt: null,
    withdrawnBy: null,
    withdrawnAt: null,
    withdrawReason: null,
    actions: {
      DRAFT: { ...NONE, addFiles: true, change: true, publish: true, delete: true },
      PUBLISHED: { ...NONE, addFiles: true, change: true, pin: true, withdraw: true },
      EXPIRED: { ...NONE, addFiles: true, change: true, withdraw: true },
      WITHDRAWN: NONE,
    }[state],
    ...over,
  }) as NoticeManageView;

export const draft = () => notice({ publishedAt: null as never, manage: manage('DRAFT') });
