import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { noticeSearch } from '../../validation/notices';
import type { HspClient } from '../client';
import {
  actOnNotice,
  changeNotice,
  createNotice,
  deleteNotice,
  getNotice,
  getNoticeAudience,
  getNoticeReadSummary,
  listAllNotices,
  listNoticeFeed,
  listNoticeReads,
  removeNoticeFile,
  type AllNoticesFilters,
  type NoticeAction,
  type NoticeChangeInput,
  type NoticeDetails,
  type NoticeFeedFilters,
  type NoticeFeedPage,
  type NoticeInput,
  type NoticeReadFilters,
} from '../notices';
import { inboxKey } from './notifications';

export const noticesKey = ['notices'] as const;
const feedKey = [...noticesKey, 'feed'] as const;
const allKey = [...noticesKey, 'all'] as const;
const oneKey = (id: string) => [...noticesKey, 'one', id] as const;
const readsKey = (id: string) => [...noticesKey, 'reads', id] as const;

/** The list is not asked again while the search text cannot be searched for. */
const searchable = <F extends { search?: string }>(filters: F) => ({
  ...filters,
  search: noticeSearch(filters.search ?? '') ?? '',
});

export function useNoticeFeed(client: HspClient, filters: NoticeFeedFilters) {
  const query = searchable(filters);
  return useQuery({
    queryKey: [...feedKey, query],
    queryFn: () => listNoticeFeed(client, query),
    placeholderData: keepPreviousData,
  });
}

/**
 * One notice. Reading a live one is this person's read receipt, so afterwards it is not "New" in the feed (AC-8.7), its Inbox item is read (AC-9.4)
 * and the numbers of the committee are other ones.
 */
export function useNotice(client: HspClient, id: string) {
  const queryClient = useQueryClient();
  return useQuery({
    queryKey: oneKey(id),
    queryFn: async () => {
      const notice = await getNotice(client, id);
      queryClient.setQueriesData<NoticeFeedPage>(
        { queryKey: feedKey },
        (page) => page && { ...page, items: page.items.map((n) => (n.id === id ? { ...n, isNew: false } : n)) },
      );
      // a first answer that is still on its way does not know this reading, and an invalidation alone would keep it
      await queryClient.cancelQueries({ queryKey: readsKey(id) });
      for (const queryKey of [feedKey, allKey, readsKey(id), inboxKey])
        void queryClient.invalidateQueries({ queryKey });
      return notice;
    },
  });
}

/** The notice as this person read it last, or undefined. It asks the server for nothing: a request would be a reading of the notice (AC-9.4). */
export const useSeenNotice = (client: HspClient, id: string): NoticeDetails | undefined =>
  useQuery({ queryKey: oneKey(id), queryFn: () => getNotice(client, id), enabled: false }).data;

export function useAllNotices(client: HspClient, filters: AllNoticesFilters) {
  const query = searchable(filters);
  return useQuery({
    queryKey: [...allKey, query],
    queryFn: () => listAllNotices(client, query),
    placeholderData: keepPreviousData,
  });
}

/** `enabled`: the person has `NOTICE_READS_VIEW` and the notice was published; nobody else asks for the numbers. */
export const useNoticeReadSummary = (client: HspClient, id: string, enabled = true) =>
  useQuery({
    queryKey: [...readsKey(id), 'summary'],
    queryFn: () => getNoticeReadSummary(client, id),
    enabled,
  });

export function useNoticeReads(client: HspClient, id: string, filters: NoticeReadFilters) {
  const query = searchable(filters);
  return useQuery({
    queryKey: [...readsKey(id), 'list', query],
    queryFn: () => listNoticeReads(client, id, query),
    placeholderData: keepPreviousData,
  });
}

/** Asked at the moment of the question "Publish?", never from the cache: the number of people must be the present one (AC-4.1). */
export const useNoticeAudience = (client: HspClient) => useMutation({ mutationFn: () => getNoticeAudience(client) });

/** After a write, and after a refusal too (often somebody else was faster), everything about notices is read again. */
function useNoticeWrite<V>(write: (v: V) => Promise<NoticeDetails>) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: write,
    onSuccess: (saved) => queryClient.setQueryData(oneKey(saved.id), saved),
    onSettled: () => void queryClient.invalidateQueries({ queryKey: noticesKey }),
  });
}

/** Saves a new notice (`key`), or changes one (`id`, with the version the person saw in `change`). */
export const useSaveNotice = (client: HspClient) =>
  useNoticeWrite((v: { key: string; form: NoticeInput } | { id: string; change: NoticeChangeInput }) =>
    'key' in v ? createNotice(client, v.key, v.form) : changeNotice(client, v.id, v.change),
  );

/** Publish, pin, unpin or withdraw. */
export const useNoticeAction = (client: HspClient) =>
  useNoticeWrite(({ id, ...action }: NoticeAction & { id: string }) => actOnNotice(client, id, action));

/** "Remove file". It is finished when the notice was read again, so the next removal has the new version. */
export function useRemoveNoticeFile(client: HspClient, id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (v: { fileId: string; version: number }) => removeNoticeFile(client, id, v.fileId, v.version),
    onSettled: () => queryClient.invalidateQueries({ queryKey: noticesKey }),
  });
}

/** After a deletion the notice itself is not asked for again: its page is about to close. */
export function useDeleteNotice(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (v: { id: string; version: number }) => deleteNotice(client, v.id, v.version),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: allKey }),
    onError: () => void queryClient.invalidateQueries({ queryKey: noticesKey }),
  });
}
