import { describe, expect, it } from 'vitest';
import { createHspClient } from './client';
import {
  getCollectionsReport,
  getComplaintStatistics,
  getDashboardCollections,
  getDashboardComplaints,
  getDashboardIncomeExpenses,
} from './reports';

function recorder() {
  const asked: string[] = [];
  const fetch = (async (request: Request) => {
    const url = new URL(request.url);
    asked.push(`${request.method} ${url.pathname}${url.search}`);
    return new Response('{}', { status: 200, headers: { 'content-type': 'application/json' } });
  }) as unknown as typeof globalThis.fetch;
  return { asked, client: createHspClient({ baseUrl: 'http://api.test', fetch }) };
}

describe('calls of the dashboard and the reports (F-012 T-12)', () => {
  it('each part has its own address, with the month', async () => {
    const { asked, client } = recorder();
    await getDashboardCollections(client, '2026-12');
    await getDashboardIncomeExpenses(client, '2026-12');
    await getDashboardComplaints(client, '2026-12');
    await getCollectionsReport(client, '2026-27');
    expect(asked).toEqual([
      'GET /api/v1/dashboard/collections?month=2026-12',
      'GET /api/v1/dashboard/income-expenses?month=2026-12',
      'GET /api/v1/dashboard/complaints?month=2026-12',
      'GET /api/v1/reports/collections-expenses?financialYear=2026-27',
    ]);
  });
  it('the statistics are asked for a month or a year, never both', async () => {
    const { asked, client } = recorder();
    await getComplaintStatistics(client, { kind: 'MONTH', value: '2026-12' });
    await getComplaintStatistics(client, { kind: 'FINANCIAL_YEAR', value: '2026-27' });
    expect(asked).toEqual([
      'GET /api/v1/reports/complaint-statistics?month=2026-12',
      'GET /api/v1/reports/complaint-statistics?financialYear=2026-27',
    ]);
  });
});
