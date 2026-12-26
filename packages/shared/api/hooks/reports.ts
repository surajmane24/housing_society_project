import { useQuery } from '@tanstack/react-query';
import type { Period } from '../../format/period';
import type { HspClient } from '../client';
import {
  getCollectionsReport,
  getComplaintStatistics,
  getDashboardCollections,
  getDashboardComplaints,
  getDashboardIncomeExpenses,
} from '../reports';

/**
 * Never kept after the screen closes and never shown for another period while the new one loads: an old figure must not stand under a new
 * heading (F-012 AC-3.10).
 */
const FRESH = { staleTime: 0, gcTime: 0 } as const;

/** `enabled` is the permission of the part: what a person may not see is not asked for (AC-3.2, 3.3). */
export const useDashboardCollections = (client: HspClient, month: string, enabled: boolean) =>
  useQuery({
    queryKey: ['dashboard', 'collections', month],
    queryFn: () => getDashboardCollections(client, month),
    enabled,
    ...FRESH,
  });

export const useDashboardIncomeExpenses = (client: HspClient, month: string, enabled: boolean) =>
  useQuery({
    queryKey: ['dashboard', 'income-expenses', month],
    queryFn: () => getDashboardIncomeExpenses(client, month),
    enabled,
    ...FRESH,
  });

export const useDashboardComplaints = (client: HspClient, month: string, enabled: boolean) =>
  useQuery({
    queryKey: ['dashboard', 'complaints', month],
    queryFn: () => getDashboardComplaints(client, month),
    enabled,
    ...FRESH,
  });

export const useCollectionsReport = (client: HspClient, financialYear: string) =>
  useQuery({
    queryKey: ['reports', 'collections-expenses', financialYear],
    queryFn: () => getCollectionsReport(client, financialYear),
    ...FRESH,
  });

export const useComplaintStatistics = (client: HspClient, period: Period) =>
  useQuery({
    queryKey: ['reports', 'complaint-statistics', period.kind, period.value],
    queryFn: () => getComplaintStatistics(client, period),
    ...FRESH,
  });
