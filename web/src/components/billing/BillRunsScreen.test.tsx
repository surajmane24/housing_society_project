import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { addMonths, currentMonthIst, formatMonth } from '@hsp/shared/format';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, ME, problem, renderApp } from '@/test/renderApp';
import { BillRunsScreen } from './BillRunsScreen';

const admin = { ...ME, permissions: ['PROFILE_OWN', 'BILLING_MANAGE', 'BILLS_VIEW'] };
const current = currentMonthIst();
const first = addMonths(current, -2);
const settings = {
  autoBilling: true,
  billDay: 5,
  dueDays: 15,
  billsExist: false,
  firstBillingMonth: first,
  firstOpenMonth: first,
};
const runPage = (items: unknown[]) => ({ items, page: 0, size: 20, totalItems: items.length });
const preview = (extra: Record<string, unknown> = {}) => ({
  month: current,
  billDate: '2026-12-18',
  dueDate: '2027-01-02',
  flatsToBill: 2,
  flatsAlreadyBilled: 1,
  flatsSkipped: 1,
  flatsSkippedNothing: 0,
  grandTotal: '6837.50',
  heads: [{ headId: 'h1', name: 'Maintenance', lines: 2, total: '4337.50' }],
  skipped: [{ flatId: 'f3', label: 'BL-G01', reason: 'NOTHING_TO_CHARGE' }],
  problems: [],
  flats: [
    { flatId: 'f1', label: 'BL-101', billedTo: ['Asha Rao'], total: '3837.50', lines: [] },
    { flatId: 'f2', label: 'BL-102', billedTo: [], total: '3000.00', lines: [] },
  ],
  ...extra,
});
const base = (more: Record<string, (r: Request) => Response> = {}) =>
  fakeServer({
    'GET /api/v1/me': () => json(admin),
    'GET /api/v1/billing-settings': () => json(settings),
    'GET /api/v1/bill-runs': () => json(runPage([])),
    ...more,
  });

describe('bill runs (S-22, S-23; AC-8.1, 9.1, 12.4)', () => {
  it('offers the months from the first billing month to next month, and the automatic billing line', async () => {
    renderApp(<BillRunsScreen />, { fetch: base().fetch });
    const select = await screen.findByLabelText('Month');
    expect(
      within(select)
        .getAllByRole('option')
        .map((o) => o.textContent),
    ).toEqual([first, addMonths(current, -1), current, addMonths(current, 1)].map((m) => formatMonth(m)));
    expect(select).toHaveValue(current);
    expect(
      await screen.findByText('Automatic billing is on: bills are made on day 5 of the month.'),
    ).toBeInTheDocument();
  });

  it('previews the month: summary, per head, skipped flats and the flats with "owner not recorded"', async () => {
    const s = base({ 'GET /api/v1/bill-runs/preview': () => json(preview()) });
    renderApp(<BillRunsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Preview' }));
    const panel = await screen.findByTestId('bill-preview');
    expect(within(panel).getByText('₹6,837.50')).toBeInTheDocument();
    expect(within(panel).getByText('Maintenance: 2 lines')).toBeInTheDocument();
    expect(within(panel).getByText('BL-G01: Nothing to charge')).toBeInTheDocument();
    expect(within(panel).getByText('Owner not recorded')).toBeInTheDocument();
    expect(within(panel).getByRole('button', { name: 'Generate 2 bills' })).toBeEnabled();
  });

  it('generates after the question and says how many bills were made; the preview goes away', async () => {
    const s = base({
      'GET /api/v1/bill-runs/preview': () => json(preview()),
      'POST /api/v1/bill-runs': () =>
        json({ id: 'r1', month: current, status: 'DONE', billsMade: 2, total: '6837.50' }, 201),
    });
    renderApp(<BillRunsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Preview' }));
    await userEvent.click(await screen.findByRole('button', { name: 'Generate 2 bills' }));
    const dialog = await screen.findByRole('alertdialog');
    expect(within(dialog).getByText(/2 bills, total ₹6,837.50/)).toBeInTheDocument();
    await userEvent.click(within(dialog).getByRole('button', { name: 'Generate' }));
    expect(await screen.findByText(/2 bills were made/)).toBeInTheDocument();
    expect(s.calls.find((c) => c.key === 'POST /api/v1/bill-runs')!.body).toEqual({ month: current });
    expect(screen.queryByTestId('bill-preview')).not.toBeInTheDocument();
  });

  it('next month can be previewed but not generated', async () => {
    const next = addMonths(current, 1);
    const s = base({ 'GET /api/v1/bill-runs/preview': () => json(preview({ month: next })) });
    renderApp(<BillRunsScreen />, { fetch: s.fetch });
    await userEvent.selectOptions(await screen.findByLabelText('Month'), next);
    await userEvent.click(screen.getByRole('button', { name: 'Preview' }));
    expect(await screen.findByRole('button', { name: 'Generate 2 bills' })).toBeDisabled();
    expect(screen.getByText('Bills for the next month cannot be generated yet.')).toBeInTheDocument();
  });

  it('a problem in the preview is shown in red and blocks Generate', async () => {
    const problems = [{ flatId: 'f1', label: 'BL-101', code: 'TOTAL_TOO_LARGE', total: '99999999.00' }];
    const s = base({ 'GET /api/v1/bill-runs/preview': () => json(preview({ problems })) });
    renderApp(<BillRunsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Preview' }));
    expect(await screen.findByText(/The total of BL-101 is too large/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Generate 2 bills' })).toBeDisabled();
  });

  it.each([
    ['BILLING_BUSY', problem(409, 'BILLING_BUSY'), /Billing is busy/],
    [
      'BILL_RUN_FAILED',
      problem(422, 'BILL_RUN_FAILED', { failureCode: 'TOTAL_TOO_LARGE', flatLabel: 'BL-101', runId: 'r9' }),
      /The total of flat BL-101 is too large/,
    ],
  ])('shows %s as a message', async (_code, response, text) => {
    const s = base({
      'GET /api/v1/bill-runs/preview': () => json(preview()),
      'POST /api/v1/bill-runs': () => response,
    });
    renderApp(<BillRunsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Preview' }));
    await userEvent.click(await screen.findByRole('button', { name: 'Generate 2 bills' }));
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Generate' }));
    expect(await screen.findByText(text)).toBeInTheDocument();
  });

  it('lists earlier runs: "System" for the automatic one, and a failed run with its reason', async () => {
    const items = [
      {
        id: 'r1',
        month: current,
        trigger: 'SYSTEM',
        status: 'DONE',
        billsMade: 4,
        flatsSkipped: 1,
        total: '100.00',
        startedAt: '2026-12-05T04:00:00Z',
      },
      {
        id: 'r2',
        month: first,
        trigger: 'MANUAL',
        startedByName: 'Asha Patil',
        status: 'FAILED',
        failureCode: 'TOTAL_TOO_LARGE',
        failureFlatLabel: 'BL-101',
        billsMade: 0,
        total: '0.00',
        startedAt: '2026-12-05T04:00:00Z',
      },
    ];
    renderApp(<BillRunsScreen />, { fetch: base({ 'GET /api/v1/bill-runs': () => json(runPage(items)) }).fetch });
    expect(await screen.findAllByText('System')).not.toHaveLength(0);
    expect(screen.getByText('Failed')).toBeInTheDocument();
    expect(document.querySelector('[data-stacked="bills"]')).toHaveTextContent('Bills: 4'); // not a bare "4" on a phone (B-133)
    expect(screen.getAllByText('The total of flat BL-101 is too large.').length).toBeGreaterThan(0);
    expect(screen.getByRole('link', { name: `Open the run of ${formatMonth(current)}` })).toHaveAttribute(
      'href',
      '/billing/runs/r1',
    );
  });

  it('without a first billing month it says billing is not ready and offers no preview', async () => {
    const s = base({ 'GET /api/v1/billing-settings': () => json({ ...settings, firstBillingMonth: null }) });
    renderApp(<BillRunsScreen />, { fetch: s.fetch });
    expect(await screen.findByText(/Billing is not ready/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Preview' })).not.toBeInTheDocument();
  });
});
