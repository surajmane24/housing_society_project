import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import type { HspClient } from '../client';
import {
  getInboxItem,
  getUnreadCount,
  listInboxItems,
  markAllInboxItemsRead,
  markInboxItemRead,
  type InboxFilters,
} from '../notifications';

export const inboxKey = ['inbox'] as const;
export const unreadCountKey = [...inboxKey, 'unread-count'] as const;

/** AC-4.2: the bell and the home screen ask again every minute and when the window gets focus. */
export const UNREAD_COUNT_REFETCH_MS = 60_000;

export const useInboxItems = (client: HspClient, filters: InboxFilters) =>
  useQuery({
    queryKey: [...inboxKey, 'list', filters],
    queryFn: () => listInboxItems(client, filters),
    placeholderData: keepPreviousData,
  });

export const useUnreadCount = (client: HspClient, enabled = true) =>
  useQuery({
    queryKey: unreadCountKey,
    queryFn: () => getUnreadCount(client),
    refetchInterval: UNREAD_COUNT_REFETCH_MS,
    refetchOnWindowFocus: true,
    enabled,
  });

export const useInboxItem = (client: HspClient, id: string, enabled = true) =>
  useQuery({ queryKey: [...inboxKey, 'item', id], queryFn: () => getInboxItem(client, id), enabled });

/** Opening an item marks it read; the list and the count change. */
export function useMarkRead(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => markInboxItemRead(client, id),
    onSuccess: (item) => {
      queryClient.setQueryData([...inboxKey, 'item', item.id], item);
      void queryClient.invalidateQueries({ queryKey: inboxKey });
    },
  });
}

export function useMarkAllRead(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: () => markAllInboxItemsRead(client),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: inboxKey }),
  });
}
