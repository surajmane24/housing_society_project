import type { Period } from '../format/period';
import type { HspClient } from './client';
import { download, type DownloadedFile, type ExportFileFormat } from './files';
import type { components } from './schema';

type S = components['schemas'];
export type DashboardCollections = S['DashboardCollections'];
export type DashboardIncomeExpenses = S['DashboardIncomeExpenses'];
export type DashboardComplaints = S['DashboardComplaints'];
export type CollectionsReport = S['CollectionsReport'];
export type ComplaintStatistics = S['ComplaintStatistics'];
export type DuesOverview = S['DuesOverview'];
export type ComplaintsClosed = S['ComplaintsClosed'];
export type SpentInCategory = S['ExpenseSummaryRow'];

/**
 * The dashboard and the reports (F-012, E1 to E4 and E6). Every sum comes from the server, nothing is added up here. An amount that is null or
 * absent is one the person may not see: leave the line out, never show ₹0.00.
 */

function need<T>(data: T | undefined): T {
  if (data === undefined || data === null) throw new Error('Empty response');
  return data;
}

export async function getDashboardCollections(client: HspClient, month: string): Promise<DashboardCollections> {
  const { data } = await client.GET('/api/v1/dashboard/collections', { params: { query: { month } } });
  return need(data);
}

export async function getDashboardIncomeExpenses(client: HspClient, month: string): Promise<DashboardIncomeExpenses> {
  const { data } = await client.GET('/api/v1/dashboard/income-expenses', { params: { query: { month } } });
  return need(data);
}

export async function getDashboardComplaints(client: HspClient, month: string): Promise<DashboardComplaints> {
  const { data } = await client.GET('/api/v1/dashboard/complaints', { params: { query: { month } } });
  return need(data);
}

export async function getCollectionsReport(client: HspClient, financialYear: string): Promise<CollectionsReport> {
  const { data } = await client.GET('/api/v1/reports/collections-expenses', { params: { query: { financialYear } } });
  return need(data);
}

/** The server takes a month or a financial year, never both. */
export async function getComplaintStatistics(client: HspClient, period: Period): Promise<ComplaintStatistics> {
  const { data } = await client.GET('/api/v1/reports/complaint-statistics', { params: { query: periodQuery(period) } });
  return need(data);
}

const periodQuery = (period: Period) =>
  period.kind === 'MONTH' ? { month: period.value } : { financialYear: period.value };

/** A report as Excel or PDF (E5, E7). The year of the collections report is a period too. */
export async function downloadReportFile(
  client: HspClient,
  report: 'collections-expenses' | 'complaint-statistics',
  period: Period,
  format: ExportFileFormat,
): Promise<DownloadedFile> {
  const { data, response } =
    report === 'collections-expenses'
      ? await client.GET('/api/v1/reports/collections-expenses/export', {
          params: { query: { financialYear: period.value, format } },
          parseAs: 'blob',
        })
      : await client.GET('/api/v1/reports/complaint-statistics/export', {
          params: { query: { ...periodQuery(period), format } },
          parseAs: 'blob',
        });
  return download(response, data as Blob | undefined, `HSP-${report}.${format}`);
}
