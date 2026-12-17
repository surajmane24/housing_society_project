import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  addCoTenant,
  addFamily,
  addOwner,
  correctLinkDates,
  endLink,
  endPreview,
  flatHistory,
  makePrimary,
  moveOut,
  removeLinkByMistake,
  startTenancy,
  transferFlat,
  updateTenancy,
  type AddOwnerInput,
  type CoTenantInput,
  type EndPreviewInput,
  type FamilyInput,
  type LinkDatesInput,
  type TenancyInput,
  type TenancyUpdateInput,
  type TransferInput,
} from '../households';
import {
  addMyFamily,
  confirmProposals,
  endMyFamily,
  listMyFlats,
  listProposals,
  type ConfirmLinksInput,
  type MyFamilyInput,
} from '../myFlats';
import type { HspClient } from '../client';
import { meQueryKey } from './auth';
import { peopleQueryKey } from './people';
import { flatQueryKey, flatsQueryKey } from './structure';
import type { FlatDetails } from '../structure';

export const historyQueryKey = (flatId: string) => ['flats', 'history', flatId] as const;
export const myFlatsQueryKey = ['my-flats'] as const;
export const proposalsQueryKey = ['flat-link-proposals'] as const;

/**
 * A change of a household changes the flat (occupancy, names in the list), the history, the people (roles, flats, status), the
 * session of the person (`me`: flat labels, menu) and the proposals. One place invalidates all of them.
 */
function useAfterLinkChange() {
  const queryClient = useQueryClient();
  return (flatId: string, details?: FlatDetails) => {
    if (details) queryClient.setQueryData(flatQueryKey(flatId), details);
    void queryClient.invalidateQueries({ queryKey: flatsQueryKey });
    void queryClient.invalidateQueries({ queryKey: historyQueryKey(flatId) });
    void queryClient.invalidateQueries({ queryKey: peopleQueryKey });
    void queryClient.invalidateQueries({ queryKey: myFlatsQueryKey });
    void queryClient.invalidateQueries({ queryKey: proposalsQueryKey });
    void queryClient.invalidateQueries({ queryKey: meQueryKey });
  };
}

/** The ended links of a flat, newest first (AC-8.1). */
export function useFlatHistory(client: HspClient, flatId: string, page: number, enabled = true) {
  return useQuery({
    queryKey: [...historyQueryKey(flatId), page],
    queryFn: () => flatHistory(client, flatId, { page, size: 10 }),
    placeholderData: keepPreviousData,
    enabled,
  });
}

export function useAddOwner(client: HspClient, flatId: string) {
  const after = useAfterLinkChange();
  return useMutation({
    mutationFn: (input: AddOwnerInput) => addOwner(client, flatId, input),
    onSuccess: (result) => after(flatId, result.flat),
  });
}

export function useTransfer(client: HspClient, flatId: string) {
  const after = useAfterLinkChange();
  return useMutation({
    mutationFn: (input: TransferInput) => transferFlat(client, flatId, input),
    onSuccess: (details) => after(flatId, details),
  });
}

export function useStartTenancy(client: HspClient, flatId: string) {
  const after = useAfterLinkChange();
  return useMutation({
    mutationFn: (input: TenancyInput) => startTenancy(client, flatId, input),
    onSuccess: (details) => after(flatId, details),
  });
}

export function useUpdateTenancy(client: HspClient, flatId: string, tenancyId: string) {
  const after = useAfterLinkChange();
  return useMutation({
    mutationFn: (input: TenancyUpdateInput) => updateTenancy(client, flatId, tenancyId, input),
    onSuccess: (details) => after(flatId, details),
  });
}

export function useAddCoTenant(client: HspClient, flatId: string, tenancyId: string) {
  const after = useAfterLinkChange();
  return useMutation({
    mutationFn: (input: CoTenantInput) => addCoTenant(client, flatId, tenancyId, input),
    onSuccess: (result) => after(flatId, result.flat),
  });
}

export function useMoveOut(client: HspClient, flatId: string, tenancyId: string) {
  const after = useAfterLinkChange();
  return useMutation({
    mutationFn: (input: { date: string; version: number }) => moveOut(client, flatId, tenancyId, input),
    onSuccess: (details) => after(flatId, details),
  });
}

export function useAddFamily(client: HspClient, flatId: string) {
  const after = useAfterLinkChange();
  return useMutation({
    mutationFn: (input: FamilyInput) => addFamily(client, flatId, input),
    onSuccess: (result) => after(flatId, result.flat),
  });
}

export function useEndLink(client: HspClient, flatId: string) {
  const after = useAfterLinkChange();
  return useMutation({
    mutationFn: (input: { linkId: string; date: string; version: number }) =>
      endLink(client, flatId, input.linkId, { date: input.date, version: input.version }),
    onSuccess: (details) => after(flatId, details),
  });
}

export function useMakePrimary(client: HspClient, flatId: string) {
  const after = useAfterLinkChange();
  return useMutation({
    mutationFn: (input: { linkId: string; version: number }) =>
      makePrimary(client, flatId, input.linkId, input.version),
    onSuccess: (details) => after(flatId, details),
  });
}

export function useCorrectDates(client: HspClient, flatId: string) {
  const after = useAfterLinkChange();
  return useMutation({
    mutationFn: (input: { linkId: string } & LinkDatesInput) =>
      correctLinkDates(client, flatId, input.linkId, {
        movedInOn: input.movedInOn,
        ...(input.movedOutOn ? { movedOutOn: input.movedOutOn } : {}),
        version: input.version,
      }),
    onSuccess: (details) => after(flatId, details),
  });
}

export function useRemoveLink(client: HspClient, flatId: string) {
  const after = useAfterLinkChange();
  return useMutation({
    mutationFn: (input: { linkId: string; version: number }) =>
      removeLinkByMistake(client, flatId, input.linkId, input.version),
    onSuccess: (details) => after(flatId, details),
  });
}

/** Who would lose access (asked before the confirm button; nothing is saved). Runs when `input` is given. */
export function useEndPreview(client: HspClient, flatId: string, input: EndPreviewInput | null) {
  return useQuery({
    queryKey: ['flats', 'end-preview', flatId, input],
    queryFn: () => endPreview(client, flatId, input as EndPreviewInput),
    enabled: input !== null,
  });
}

/** My flats (S-18). */
export function useMyFlats(client: HspClient, enabled = true) {
  return useQuery({ queryKey: myFlatsQueryKey, queryFn: () => listMyFlats(client), enabled });
}

export function useAddMyFamily(client: HspClient, flatId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: MyFamilyInput) => addMyFamily(client, flatId, input),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: myFlatsQueryKey }),
  });
}

export function useEndMyFamily(client: HspClient, flatId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: { linkId: string; date: string; version: number }) =>
      endMyFamily(client, flatId, input.linkId, { date: input.date, version: input.version }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: myFlatsQueryKey }),
  });
}

/** The proposals of "Link residents to flats" (S-16). */
export function useProposals(client: HspClient, page: number, enabled = true) {
  return useQuery({
    queryKey: [...proposalsQueryKey, page],
    queryFn: () => listProposals(client, { page, size: 20 }),
    placeholderData: keepPreviousData,
    enabled,
  });
}

export function useConfirmProposals(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: ConfirmLinksInput) => confirmProposals(client, input),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: proposalsQueryKey });
      void queryClient.invalidateQueries({ queryKey: peopleQueryKey });
      void queryClient.invalidateQueries({ queryKey: flatsQueryKey });
      void queryClient.invalidateQueries({ queryKey: myFlatsQueryKey });
    },
  });
}
