import { keepPreviousData, useMutation, useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query';
import { complaintSearch } from '../../validation/complaints';
import type { HspClient } from '../client';
import {
  actAsHandler,
  actAsRaiser,
  getComplaint,
  getComplaintFigures,
  getMyComplaint,
  isComplaintChanged,
  listComplaintHandlers,
  listComplaints,
  listMyComplaints,
  raiseComplaint,
  removeMyComplaintPhoto,
  type ComplaintFilters,
  type ComplaintInput,
  type HandlerStep,
  type MyComplaintsFilters,
  type RaiserStep,
} from '../complaints';
import { inboxKey } from './notifications';

/**
 * Two families that never share a key: what a handler read can never be shown by a screen of the raiser, also not from the cache and also not when
 * one person is both (AC-4.4).
 */
export const myComplaintsKey = ['my-complaints'] as const;
export const complaintsKey = ['complaints'] as const;
const myOneKey = (id: string) => [...myComplaintsKey, 'one', id] as const;
const oneKey = (id: string) => [...complaintsKey, 'one', id] as const;

/** The list is not asked again while the search text cannot be searched for. */
const searchable = <F extends { search?: string }>(filters: F) => ({
  ...filters,
  search: complaintSearch(filters.search ?? '') ?? '',
});

/** Opening a complaint marked the own Inbox items about it Read on the server (AC-4.8). */
const opened = <T>(queryClient: QueryClient, complaint: T): T => {
  void queryClient.invalidateQueries({ queryKey: inboxKey });
  return complaint;
};

/**
 * After a write, and after a refusal too, everything about complaints is read again. When somebody else was faster the refusal waits for it: next to
 * "changed by someone else" the person reads the status as it is now, never the old one.
 */
const readAgain = (queryClient: QueryClient, error: unknown): Promise<unknown> | undefined => {
  const read = Promise.all([
    queryClient.invalidateQueries({ queryKey: myComplaintsKey }),
    queryClient.invalidateQueries({ queryKey: complaintsKey }),
  ]);
  return isComplaintChanged(error) ? read : undefined;
};

export function useMyComplaints(client: HspClient, filters: MyComplaintsFilters, enabled = true) {
  const query = searchable(filters);
  return useQuery({
    queryKey: [...myComplaintsKey, 'list', query],
    queryFn: () => listMyComplaints(client, query),
    enabled,
    placeholderData: keepPreviousData,
  });
}

/** The own complaint in the resident view. */
export function useMyComplaint(client: HspClient, id: string, enabled = true) {
  const queryClient = useQueryClient();
  return useQuery({
    queryKey: myOneKey(id),
    queryFn: async () => opened(queryClient, await getMyComplaint(client, id)),
    enabled,
  });
}

export function useRaiseComplaint(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (v: { key: string; form: ComplaintInput }) => raiseComplaint(client, v.key, v.form),
    onSettled: (_saved, error) => readAgain(queryClient, error),
  });
}

/** Comment, confirm, "not solved", withdraw or rate. */
export function useRaiserStep(client: HspClient, id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (step: RaiserStep) => actAsRaiser(client, id, step),
    onSuccess: (saved) => queryClient.setQueryData(myOneKey(id), saved),
    onSettled: (_saved, error) => readAgain(queryClient, error),
  });
}

/** The raiser takes back an own photo. */
export function useRemoveMyComplaintPhoto(client: HspClient, id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (v: { photoId: string; key: string }) => removeMyComplaintPhoto(client, id, v.photoId, v.key),
    onSettled: (_saved, error) => readAgain(queryClient, error),
  });
}

export function useComplaints(client: HspClient, filters: ComplaintFilters) {
  const query = searchable(filters);
  return useQuery({
    queryKey: [...complaintsKey, 'list', query],
    queryFn: () => listComplaints(client, query),
    placeholderData: keepPreviousData,
  });
}

export const useComplaintFigures = (client: HspClient) =>
  useQuery({ queryKey: [...complaintsKey, 'figures'], queryFn: () => getComplaintFigures(client) });

/** A complaint in the handler view. `enabled`: only for a person with `COMPLAINTS_MANAGE`; nobody else asks for it. */
export function useComplaint(client: HspClient, id: string, enabled = true) {
  const queryClient = useQueryClient();
  return useQuery({
    queryKey: oneKey(id),
    queryFn: async () => opened(queryClient, await getComplaint(client, id)),
    enabled,
  });
}

/** Who can be assigned now: asked again each time the choice is opened. */
export const useComplaintHandlers = (client: HspClient, enabled = true) =>
  useQuery({ queryKey: [...complaintsKey, 'handlers'], queryFn: () => listComplaintHandlers(client), enabled });

/** Every step of a handler, notes, replies and removals included. */
export function useHandlerStep(client: HspClient, id: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (step: HandlerStep) => actAsHandler(client, id, step),
    onSuccess: (saved) => queryClient.setQueryData(oneKey(id), saved),
    onSettled: (_saved, error) => readAgain(queryClient, error),
  });
}
