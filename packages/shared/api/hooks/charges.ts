import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  cancelCharge,
  getCharge,
  getChargeDefaults,
  issueCharge,
  listCharges,
  previewCharge,
  type CancelChargeInput,
  type ChargeFilters,
  type OneTimeChargeInput,
} from '../charges';
import type { HspClient } from '../client';
import { chargesKey, useAfterBillChange } from './billing';

/** Today and the proposed due date from the server: asked again each time the form opens, never from the cache of another day. */
export const useChargeDefaults = (client: HspClient) =>
  useQuery({
    queryKey: [...chargesKey, 'defaults'],
    queryFn: () => getChargeDefaults(client),
    gcTime: 0,
    refetchOnWindowFocus: false,
  });

export const usePreviewCharge = (client: HspClient) =>
  useMutation({ mutationFn: (input: OneTimeChargeInput) => previewCharge(client, input) });

export function useIssueCharge(client: HspClient) {
  const after = useAfterBillChange();
  return useMutation({
    mutationFn: (v: { key: string; charge: OneTimeChargeInput; previewToken: string }) =>
      issueCharge(client, v.key, v.charge, v.previewToken),
    onSuccess: after,
  });
}

export const useCharges = (client: HspClient, filters: ChargeFilters) =>
  useQuery({
    queryKey: [...chargesKey, 'list', filters],
    queryFn: () => listCharges(client, filters),
    placeholderData: keepPreviousData,
  });

export const useCharge = (client: HspClient, id: string, enabled = true) =>
  useQuery({ queryKey: [...chargesKey, 'one', id], queryFn: () => getCharge(client, id), enabled });

export function useCancelCharge(client: HspClient, id: string) {
  const after = useAfterBillChange();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: CancelChargeInput) => cancelCharge(client, id, input),
    onSuccess: after,
    // a refusal often means that the bills changed: show the current number of live bills
    onError: () => void queryClient.invalidateQueries({ queryKey: [...chargesKey, 'one', id] }),
  });
}
