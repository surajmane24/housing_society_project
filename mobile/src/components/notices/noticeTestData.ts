import type { NoticeDetails, NoticeFeedItem, NoticeListItem, NoticeManageView } from '@hsp/shared/api';
import { ME } from '@/test/server';

export const NOTICE_ID = '00000000-0000-4000-8000-0000000008a1';
export const manager = {
  ...ME,
  permissions: ['PROFILE_OWN', 'NOTICES_VIEW', 'NOTICES_VIEW_WITHOUT_FLAT', 'NOTICES_MANAGE', 'NOTICE_READS_VIEW'],
};
export const owner = { ...ME, name: 'Ravi', roles: ['OWNER'], permissions: ['PROFILE_OWN', 'NOTICES_VIEW'] };
export const treasurer = {
  ...ME,
  roles: ['TREASURER'],
  permissions: ['PROFILE_OWN', 'NOTICES_VIEW', 'NOTICES_VIEW_WITHOUT_FLAT'],
};
/** Every character of it has to appear as typed (AC-9.2). */
export const HOSTILE =
  '<b>Water</b> <script>alert(1)</script>\n**bold** [pay](http://example.test) https://example.test';

export const feedItem = (over: Partial<NoticeFeedItem> = {}): NoticeFeedItem => ({
  type: 'NOTICE',
  id: 'n1',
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

export const listItem = (over: Partial<NoticeListItem> = {}): NoticeListItem => ({
  id: 'n1',
  title: 'Water supply shut on 26 December',
  category: 'WATER_ELECTRICITY',
  state: 'PUBLISHED',
  urgent: false,
  pinned: true,
  publishedAt: '2026-12-24T13:10:00Z',
  showUntil: '2026-12-26',
  files: 2,
  read: { read: 132, readers: 410 },
  ...over,
});

export const page = (items: unknown[], totalItems = items.length) => ({ items, page: 0, size: 20, totalItems });

/** What a reader gets: the server sends `null` for what is absent. */
export const notice = (over: object = {}) =>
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
  }) as unknown as NoticeDetails;

/** The part only a manager gets; every action allowed, to prove that the phone offers none of them (Q17). */
export const manage = (state: NoticeManageView['state'], over: object = {}) => ({
  version: 4,
  state,
  showUntil: null,
  createdBy: { memberId: ME.memberId, name: 'Asha Patil' },
  createdAt: '2026-12-24T12:40:00Z',
  publishedBy: state === 'DRAFT' ? null : { memberId: ME.memberId, name: 'Asha Patil' },
  actions: { change: true, publish: true, delete: true, pin: true, unpin: true, withdraw: true },
  ...over,
});
