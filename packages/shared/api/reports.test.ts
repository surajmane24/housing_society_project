import { describe, expect, it } from 'vitest';
import { createHspClient } from './client';
import { downloadDuesExport } from './dues';
import { downloadExpensesExport } from './expenses';
import { downloadPaymentsExport } from './payments';
import {
  downloadReportFile,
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
  it('the files: the period or the filters and the order of the list, and the format', async () => {
    const { asked, client } = recorder();
    await downloadReportFile(client, 'collections-expenses', { kind: 'FINANCIAL_YEAR', value: '2026-27' }, 'xlsx');
    await downloadReportFile(client, 'complaint-statistics', { kind: 'MONTH', value: '2026-12' }, 'pdf');
    await downloadReportFile(client, 'complaint-statistics', { kind: 'FINANCIAL_YEAR', value: '2026-27' }, 'pdf');
    const file = await downloadDuesExport(
      client,
      { view: '', band: 'D1_30', search: '', sort: 'totalDues,desc' },
      'pdf',
    );
    expect(asked).toEqual([
      'GET /api/v1/reports/collections-expenses/export?financialYear=2026-27&format=xlsx',
      'GET /api/v1/reports/complaint-statistics/export?month=2026-12&format=pdf',
      'GET /api/v1/reports/complaint-statistics/export?financialYear=2026-27&format=pdf',
      'GET /api/v1/dues/export?band=D1_30&sort=totalDues%2Cdesc&format=pdf',
    ]);
    expect(file.fileName).toBe('HSP-dues.pdf'); // the answer of this test names none
  });
  it('the payments and the expenses: Excel only, and nothing is sent without a period (AC-10.1, 10.3)', async () => {
    const { asked, client } = recorder();
    const day = { receivedFrom: '2026-04-01', receivedTo: '2027-03-31' };
    await downloadPaymentsExport(client, { ...day, mode: '', status: 'REVERSED', sort: 'amount,asc' });
    await downloadPaymentsExport(client, { receivedFrom: '2026-01-01', receivedTo: '2027-01-02' }); // 366 days apart
    await downloadExpensesExport(client, { month: '2026-12', financialYear: '', status: 'COUNTED', search: 'x' });
    await downloadExpensesExport(client, { month: '', financialYear: '2026-27', search: 'pump' });
    for (const filters of [{}, { receivedFrom: '2026-04-01' }, { receivedFrom: '', receivedTo: '2026-04-01' }])
      await expect(downloadPaymentsExport(client, filters)).rejects.toMatchObject({
        code: 'EXPORT_PERIOD_REQUIRED',
        details: { reason: 'MISSING' },
      });
    await expect(
      downloadPaymentsExport(client, { receivedFrom: '2026-01-01', receivedTo: '2027-01-03' }),
    ).rejects.toMatchObject({ details: { reason: 'TOO_LONG', maxDays: 366 } });
    await expect(downloadExpensesExport(client, { category: 'LIFT' })).rejects.toMatchObject({
      code: 'EXPORT_PERIOD_REQUIRED',
    });
    expect(asked).toEqual([
      'GET /api/v1/payments/export?receivedFrom=2026-04-01&receivedTo=2027-03-31&status=REVERSED&sort=amount%2Casc&format=xlsx',
      'GET /api/v1/payments/export?receivedFrom=2026-01-01&receivedTo=2027-01-02&format=xlsx',
      'GET /api/v1/expenses/export?month=2026-12&status=RECORDED&status=APPROVED&format=xlsx',
      'GET /api/v1/expenses/export?financialYear=2026-27&search=pump&format=xlsx',
    ]);
  });
});
