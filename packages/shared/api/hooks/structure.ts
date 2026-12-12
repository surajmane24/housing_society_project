import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  createFlat,
  createWing,
  deleteFlat,
  deleteWing,
  fetchFlat,
  fetchSociety,
  listFlats,
  listWings,
  saveSociety,
  updateFlat,
  updateWing,
  type FlatFilters,
  type FlatInput,
  type SocietyProfileInput,
  type WingCreateInput,
  type WingFilters,
  type WingUpdateInput,
} from '../structure';
import type { HspClient } from '../client';
import { meQueryKey } from './auth';

export const societyQueryKey = ['society'] as const;
export const wingsQueryKey = ['wings'] as const;
export const flatsQueryKey = ['flats'] as const;
export const flatQueryKey = (id: string) => ['flats', 'flat', id] as const;

/** The society profile (S-10). */
export function useSociety(client: HspClient, enabled = true) {
  return useQuery({ queryKey: societyQueryKey, queryFn: () => fetchSociety(client), enabled });
}

/** Saving replaces the cached profile; the name of the society is also in the session (`me`), so that is reloaded. */
export function useSaveSociety(client: HspClient) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: SocietyProfileInput) => saveSociety(client, input),
    onSuccess: (profile) => {
      queryClient.setQueryData(societyQueryKey, profile);
      void queryClient.invalidateQueries({ queryKey: meQueryKey });
    },
  });
}

/** The wings (S-11). The page before stays on screen while the next one loads. */
export function useWings(client: HspClient, filters: WingFilters, enabled = true) {
  return useQuery({
    queryKey: [...wingsQueryKey, 'list', filters],
    queryFn: () => listWings(client, filters),
    placeholderData: keepPreviousData,
    enabled,
  });
}

/** A wing change moves the labels of its flats, so the flat lists are stale as well. */
function useAfterWingChange() {
  const queryClient = useQueryClient();
  return () => {
    void queryClient.invalidateQueries({ queryKey: wingsQueryKey });
    void queryClient.invalidateQueries({ queryKey: flatsQueryKey });
  };
}

export function useCreateWing(client: HspClient) {
  const after = useAfterWingChange();
  return useMutation({ mutationFn: (input: WingCreateInput) => createWing(client, input), onSuccess: after });
}

export function useUpdateWing(client: HspClient, id: string) {
  const after = useAfterWingChange();
  return useMutation({ mutationFn: (input: WingUpdateInput) => updateWing(client, id, input), onSuccess: after });
}

export function useDeleteWing(client: HspClient) {
  const after = useAfterWingChange();
  return useMutation({
    mutationFn: (input: { id: string; version: number }) => deleteWing(client, input.id, input.version),
    onSuccess: after,
  });
}

/** The flat list (S-12). */
export function useFlats(client: HspClient, filters: FlatFilters, enabled = true) {
  return useQuery({
    queryKey: [...flatsQueryKey, 'list', filters],
    queryFn: () => listFlats(client, filters),
    placeholderData: keepPreviousData,
    enabled,
  });
}

export function useFlat(client: HspClient, id: string, enabled = true) {
  return useQuery({ queryKey: flatQueryKey(id), queryFn: () => fetchFlat(client, id), enabled });
}

/** Every flat change makes the lists stale (and the wing counts); the one flat is replaced by the answer. */
function useAfterFlatChange() {
  const queryClient = useQueryClient();
  return (id?: string, answer?: unknown) => {
    if (id && answer) queryClient.setQueryData(flatQueryKey(id), answer);
    void queryClient.invalidateQueries({ queryKey: [...flatsQueryKey, 'list'] });
    void queryClient.invalidateQueries({ queryKey: wingsQueryKey });
  };
}

export function useCreateFlat(client: HspClient) {
  const after = useAfterFlatChange();
  return useMutation({
    mutationFn: (input: FlatInput) => createFlat(client, input),
    onSuccess: (flat) => after(flat.id, flat),
  });
}

export function useUpdateFlat(client: HspClient, id: string) {
  const after = useAfterFlatChange();
  return useMutation({
    mutationFn: (input: FlatInput) => updateFlat(client, id, input),
    onSuccess: (flat) => after(id, flat),
  });
}

export function useDeleteFlat(client: HspClient) {
  const queryClient = useQueryClient();
  const after = useAfterFlatChange();
  return useMutation({
    mutationFn: (input: { id: string; version: number }) => deleteFlat(client, input.id, input.version),
    onSuccess: (_void, input) => {
      queryClient.removeQueries({ queryKey: flatQueryKey(input.id) });
      after();
    },
  });
}
