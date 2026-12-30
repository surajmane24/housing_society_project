import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  addChargeRate,
  cancelBill,
  cancelBillMonth,
  createChargeHead,
  deleteChargeHead,
  generateBills,
  getBill,
  getBillingSettings,
  getBillRun,
  getChargeHead,
  getChargeHeadFlats,
  getMyBill,
  listBillRuns,
  listBills,
  listChargeHeads,
  listMyBills,
  previewBills,
  removeChargeRate,
  saveBillingSettings,
  saveChargeHeadFlats,
  setChargeHeadActive,
  updateChargeHead,
  type BillFilters,
  type BillingSettingsInput,
  type ChargeHeadCreate,
  type ChargeHeadUpdate,
  type HeadFlatsInput,
  type NewRateInput,
} from '../billing';
import type { HspClient } from '../client';
import { retryWhenRefusedForAMoment } from '../retry';

export const billingSettingsKey = ['billing', 'settings'] as const;
export const chargeHeadsKey = ['billing', 'heads'] as const;
export const billsKey = ['billing', 'bills'] as const;
export const billRunsKey = ['billing', 'runs'] as const;
export const myBillsKey = ['billing', 'my-bills'] as const;
export const chargesKey = ['billing', 'charges'] as const;

/** Any change to heads, rates or settings changes what a preview says and whether billing is ready. */
function useAfterSetupChange() {
  const queryClient = useQueryClient();
  return () => {
    void queryClient.invalidateQueries({ queryKey: ['billing', 'heads'] });
    void queryClient.invalidateQueries({ queryKey: billingSettingsKey });
    void queryClient.invalidateQueries({ queryKey: ['billing', 'preview'] });
  };
}

/** Bills, runs, one-time charges and previews all change when bills are made or cancelled. */
export function useAfterBillChange() {
  const queryClient = useQueryClient();
  return () => {
    void queryClient.invalidateQueries({ queryKey: billsKey });
    void queryClient.invalidateQueries({ queryKey: billRunsKey });
    void queryClient.invalidateQueries({ queryKey: myBillsKey });
    void queryClient.invalidateQueries({ queryKey: ['billing', 'preview'] });
    void queryClient.invalidateQueries({ queryKey: billingSettingsKey });
    // F-005: a bill that is made or cancelled opens or closes a due
    void queryClient.invalidateQueries({ queryKey: ['payments'] });
    void queryClient.invalidateQueries({ queryKey: ['flat-accounts'] });
    void queryClient.invalidateQueries({ queryKey: ['dues'] });
    // F-006: the status and the unpaid sum of a charge are read from its bills
    void queryClient.invalidateQueries({ queryKey: chargesKey });
  };
}

export const useBillingSettings = (client: HspClient) =>
  useQuery({ queryKey: billingSettingsKey, queryFn: () => getBillingSettings(client) });

export function useSaveBillingSettings(client: HspClient) {
  const after = useAfterSetupChange();
  return useMutation({
    mutationFn: (input: BillingSettingsInput) => saveBillingSettings(client, input),
    onSuccess: after,
  });
}

export const useChargeHeads = (client: HspClient, active?: boolean) =>
  useQuery({ queryKey: [...chargeHeadsKey, 'list', active ?? 'all'], queryFn: () => listChargeHeads(client, active) });

export const useChargeHead = (client: HspClient, id: string) =>
  useQuery({ queryKey: [...chargeHeadsKey, 'one', id], queryFn: () => getChargeHead(client, id) });

export const useChargeHeadFlats = (client: HspClient, id: string, enabled = true) =>
  useQuery({ queryKey: [...chargeHeadsKey, 'flats', id], queryFn: () => getChargeHeadFlats(client, id), enabled });

export function useCreateChargeHead(client: HspClient) {
  const after = useAfterSetupChange();
  return useMutation({ mutationFn: (input: ChargeHeadCreate) => createChargeHead(client, input), onSuccess: after });
}

export function useUpdateChargeHead(client: HspClient, id: string) {
  const after = useAfterSetupChange();
  return useMutation({
    mutationFn: (input: ChargeHeadUpdate) => updateChargeHead(client, id, input),
    onSuccess: after,
  });
}

export function useSetChargeHeadActive(client: HspClient, id: string) {
  const after = useAfterSetupChange();
  return useMutation({
    mutationFn: (v: { version: number; active: boolean }) => setChargeHeadActive(client, id, v.version, v.active),
    onSuccess: after,
  });
}

export function useDeleteChargeHead(client: HspClient) {
  const after = useAfterSetupChange();
  return useMutation({
    mutationFn: (v: { id: string; version: number }) => deleteChargeHead(client, v.id, v.version),
    onSuccess: after,
  });
}

export function useAddChargeRate(client: HspClient, id: string) {
  const after = useAfterSetupChange();
  return useMutation({ mutationFn: (input: NewRateInput) => addChargeRate(client, id, input), onSuccess: after });
}

export function useRemoveChargeRate(client: HspClient, id: string) {
  const after = useAfterSetupChange();
  return useMutation({
    mutationFn: (v: { rateId: string; version: number }) => removeChargeRate(client, id, v.rateId, v.version),
    onSuccess: after,
  });
}

export function useSaveChargeHeadFlats(client: HspClient, id: string) {
  const after = useAfterSetupChange();
  return useMutation({
    mutationFn: (input: HeadFlatsInput) => saveChargeHeadFlats(client, id, input),
    onSuccess: after,
  });
}

export const useBillPreview = (client: HspClient, month: string, enabled = true) =>
  useQuery({
    queryKey: ['billing', 'preview', month],
    queryFn: () => previewBills(client, month),
    enabled,
    retry: retryWhenRefusedForAMoment,
  });

export function useGenerateBills(client: HspClient) {
  const after = useAfterBillChange();
  return useMutation({ mutationFn: (month: string) => generateBills(client, month), onSuccess: after });
}

export const useBillRuns = (
  client: HspClient,
  filters: { page?: number; size?: number; month?: string; status?: 'DONE' | 'FAILED' } = {},
) =>
  useQuery({
    queryKey: [...billRunsKey, 'list', filters],
    queryFn: () => listBillRuns(client, filters),
    placeholderData: keepPreviousData,
  });

export const useBillRun = (client: HspClient, id: string) =>
  useQuery({ queryKey: [...billRunsKey, 'one', id], queryFn: () => getBillRun(client, id) });

export const useBills = (client: HspClient, filters: BillFilters) =>
  useQuery({
    queryKey: [...billsKey, 'list', filters],
    queryFn: () => listBills(client, filters),
    placeholderData: keepPreviousData,
  });

export const useBill = (client: HspClient, id: string, enabled = true) =>
  useQuery({ queryKey: [...billsKey, 'one', id], queryFn: () => getBill(client, id), enabled });

export function useCancelBill(client: HspClient, id: string) {
  const after = useAfterBillChange();
  return useMutation({
    mutationFn: (input: { reason: string; version: number }) => cancelBill(client, id, input),
    onSuccess: after,
  });
}

export function useCancelBillMonth(client: HspClient) {
  const after = useAfterBillChange();
  return useMutation({
    mutationFn: (input: { month: string; confirmMonth: string; reason: string }) => cancelBillMonth(client, input),
    onSuccess: after,
  });
}

export const useMyBills = (client: HspClient, filters: { page?: number; size?: number; flatId?: string } = {}) =>
  useQuery({
    queryKey: [...myBillsKey, 'list', filters],
    queryFn: () => listMyBills(client, filters),
    placeholderData: keepPreviousData,
  });

export const useMyBill = (client: HspClient, id: string, enabled = true) =>
  useQuery({ queryKey: [...myBillsKey, 'one', id], queryFn: () => getMyBill(client, id), enabled });
