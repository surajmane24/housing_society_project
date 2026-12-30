import { currentMonthIst, financialYearOf } from '@hsp/shared/format';
import { fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import CollectionsPage from '@/app/(app)/reports/collections-expenses/page';
import StatisticsPage from '@/app/(app)/reports/complaint-statistics/page';
import { ExpensesListScreen } from '@/components/expenses/ExpensesListScreen';
import { DuesListScreen } from '@/components/payments/DuesListScreen';
import { PaymentsListScreen } from '@/components/payments/PaymentsListScreen';
import { person, statistics, yearReport } from '@/components/reports/reportTestData';
import { saveDownload } from '@/lib/saveDownload';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';

vi.mock('@/lib/saveDownload', () => ({ saveDownload: vi.fn() }));
beforeEach(() => vi.mocked(saveDownload).mockClear());

const YEAR = 'GET /api/v1/reports/collections-expenses';
const STATISTICS = 'GET /api/v1/reports/complaint-statistics';
const DUES = 'GET /api/v1/dues';
type Answer = (r: Request) => Response | Promise<Response>;

const file = (name: string) =>
  new Response('x', { status: 200, headers: { 'content-disposition': `attachment; filename="${name}"` } });
const button = (name: string) => screen.findByRole('button', { name });
const asked = (s: { fetch: unknown }, path: string) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === path)
    .map((u) => Object.fromEntries(u.searchParams.entries()));

function dues(answer: Answer, initial?: Record<string, string>) {
  const s = fakeServer({
    'GET /api/v1/me': () => json(person('TREASURER')),
    'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
    [DUES]: () => json({ items: [], page: 0, size: 20, totalItems: 0, totalDues: '0.00', totalOverdue: '0.00' }),
    [`${DUES}/export`]: answer,
  });
  renderApp(<DuesListScreen {...(initial ? { initial } : {})} />, { fetch: s.fetch });
  return s;
}

function payments(answer: Answer, initial?: Record<string, string>) {
  const s = fakeServer({
    'GET /api/v1/me': () => json(person('TREASURER')),
    'GET /api/v1/wings': () => json({ items: [], page: 0, size: 100, totalItems: 0 }),
    'GET /api/v1/payments': () =>
      json({ items: [], page: 0, size: 20, totalItems: 0, liveCount: 0, liveTotal: '0.00' }),
    'GET /api/v1/payments/export': answer,
  });
  renderApp(<PaymentsListScreen {...(initial ? { initial } : {})} />, { fetch: s.fetch });
  return s;
}

function expenses(answer: Answer) {
  const s = fakeServer({
    'GET /api/v1/me': () => json(person('TREASURER')),
    'GET /api/v1/expenses': () => json({ items: [], page: 0, size: 20, totalItems: 0, countedTotal: '0.00' }),
    'GET /api/v1/expenses/export': answer,
  });
  renderApp(<ExpensesListScreen />, { fetch: s.fetch });
  return s;
}

describe('the files of the payments and of the expenses (F-012 T-24, AC-10.1, 10.3)', () => {
  it('S-30: without both days it asks for the period and sends nothing', async () => {
    const s = payments(() => file('x.xlsx'));
    await userEvent.click(await button('Export'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Please set the period first.');
    fireEvent.change(screen.getByLabelText('Received from'), { target: { value: '2025-01-01' } });
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument());
    await userEvent.click(await button('Export'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Please set the period first.');
    fireEvent.change(screen.getByLabelText('Received until'), { target: { value: '2026-01-03' } });
    await userEvent.click(await button('Export'));
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('At most 366 days.'));
    expect(s.count('GET /api/v1/payments/export')).toBe(0);
    fireEvent.change(screen.getByLabelText('Received until'), { target: { value: '2026-01-02' } });
    await userEvent.click(await button('Export'));
    await waitFor(() => expect(saveDownload).toHaveBeenCalledTimes(1));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('S-30: the filters and the order of the list, Excel only', async () => {
    const s = payments(() => file('HSP-payments.xlsx'), {
      status: 'RECORDED',
      receivedFrom: '2026-04-01',
      receivedTo: '2027-03-31',
    });
    await userEvent.selectOptions(await screen.findByLabelText('Mode'), 'CHEQUE');
    await userEvent.click(await button('Export'));
    await waitFor(() =>
      expect(asked(s, '/api/v1/payments/export')).toEqual([
        {
          mode: 'CHEQUE',
          status: 'RECORDED',
          receivedFrom: '2026-04-01',
          receivedTo: '2027-03-31',
          sort: 'receiptNumber,desc',
          format: 'xlsx',
        },
      ]),
    );
    expect(vi.mocked(saveDownload).mock.calls[0]![0].fileName).toBe('HSP-payments.xlsx');
    expect(screen.queryByRole('button', { name: 'Download PDF' })).not.toBeInTheDocument();
  });

  it('S-30: a refusal of the server is said in words', async () => {
    payments(() => problem(400, 'EXPORT_TOO_LARGE', { reason: 'PAYMENT_ROWS', limit: 50000 }), {
      receivedFrom: '2026-04-01',
      receivedTo: '2027-03-31',
    });
    await userEvent.click(await button('Export'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Too many rows. Please choose a shorter period');
  });

  it('S-45: the month as it opens, then a financial year; with neither it asks for the period', async () => {
    const s = expenses(() => file('HSP-expenses.xlsx'));
    const month = currentMonthIst();
    const year = financialYearOf(month);
    await userEvent.click(await button('Export'));
    await waitFor(() => expect(saveDownload).toHaveBeenCalledTimes(1));
    await userEvent.selectOptions(screen.getByLabelText('Financial year'), year);
    await userEvent.selectOptions(screen.getByLabelText('Status'), 'COUNTED');
    await userEvent.click(await button('Export'));
    await waitFor(() => expect(saveDownload).toHaveBeenCalledTimes(2));
    expect(asked(s, '/api/v1/expenses/export')).toEqual([
      { month, sort: 'expenseDate,desc', format: 'xlsx' },
      { financialYear: year, status: 'APPROVED', sort: 'expenseDate,desc', format: 'xlsx' }, // both statuses are sent; this reader keeps the last
    ]);
    await userEvent.selectOptions(screen.getByLabelText('Financial year'), 'All years');
    await userEvent.click(await button('Export'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Please set the period first.');
    expect(s.count('GET /api/v1/expenses/export')).toBe(2);
    expect(screen.queryByRole('button', { name: 'Download PDF' })).not.toBeInTheDocument();
  });
});

describe('the files of the reports and of the dues list (F-012 T-21)', () => {
  it('S-60: both formats for the chosen year, saved under the name of the server (AC-8.1, 9.1)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(person('TREASURER')),
      [YEAR]: () => json(yearReport()),
      [`${YEAR}/export`]: () => file('HSP-collections-and-expenses.xlsx'),
    });
    renderApp(<CollectionsPage />, { fetch: s.fetch });
    await userEvent.click(await button('Download Excel'));
    await waitFor(() => expect(saveDownload).toHaveBeenCalledTimes(1));
    expect(vi.mocked(saveDownload).mock.calls[0]![0].fileName).toBe('HSP-collections-and-expenses.xlsx');
    await userEvent.click(await button('Download PDF'));
    const year = (screen.getByLabelText('Financial year') as HTMLSelectElement).value;
    await waitFor(() =>
      expect(asked(s, '/api/v1/reports/collections-expenses/export')).toEqual([
        { financialYear: year, format: 'xlsx' },
        { financialYear: year, format: 'pdf' },
      ]),
    );
  });

  it('S-61: the chosen month or year (AC-8.5)', async () => {
    const s = fakeServer({
      'GET /api/v1/me': () => json(person('COMMITTEE_MEMBER')),
      [STATISTICS]: () => json(statistics()),
      [`${STATISTICS}/export`]: () => file('x.pdf'),
    });
    renderApp(<StatisticsPage />, { fetch: s.fetch });
    await userEvent.click(await button('Download PDF'));
    const [first] = asked(s, '/api/v1/reports/complaint-statistics');
    await waitFor(() =>
      expect(asked(s, '/api/v1/reports/complaint-statistics/export')).toEqual([{ ...first, format: 'pdf' }]),
    );
  });

  it('S-27: the filters and the order of the list, no page (AC-8.3)', async () => {
    const s = dues(() => file('x.xlsx'), { overdueOnly: 'true', band: 'D31_60' });
    await userEvent.type(await screen.findByRole('searchbox'), 'A-1');
    // the list takes over the text a moment after the last key; the file is what the list shows
    await waitFor(() => expect(asked(s, '/api/v1/dues').at(-1)).toMatchObject({ search: 'A-1' }));
    await userEvent.click(await button('Export'));
    await waitFor(() =>
      expect(asked(s, '/api/v1/dues/export')).toEqual([
        { overdueOnly: 'true', band: 'D31_60', search: 'A-1', sort: 'totalDues,desc', format: 'xlsx' },
      ]),
    );
  });

  it('while a file is made neither button can be pressed: two presses, one request (AC-11.7)', async () => {
    let finish: (r: Response) => void = () => undefined;
    const s = dues(() => new Promise<Response>((resolve) => (finish = resolve)));
    await userEvent.dblClick(await button('Export'));
    expect(await button('Preparing…')).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Download PDF' })).toBeDisabled();
    expect(s.count(`${DUES}/export`)).toBe(1);
    finish(file('x.xlsx'));
    expect(await button('Export')).toBeEnabled();
  });

  it.each([
    [409, 'EXPORT_IN_PROGRESS', {}, 'Your last export is still being made. Please wait.'],
    [429, 'EXPORT_SERVER_BUSY', { retryAfterSeconds: 60 }, 'The server is making other files.'],
    [429, 'RATE_LIMITED', { retryAfterSeconds: 600 }, 'You made too many files in one hour. Please try again in 10'],
    [400, 'EXPORT_TOO_LARGE', { reason: 'PDF_ROWS' }, 'This list is too long for a PDF. Use Excel.'],
    [400, 'EXPORT_TOO_LARGE', { reason: 'ROWS' }, 'Too many rows.'],
    [500, 'DOCUMENT_FAILED', {}, 'The PDF could not be made. Try again.'],
  ])('%i %s is said in words and nothing is saved', async (status, code, extra, words) => {
    dues(() => problem(status, code, extra));
    await userEvent.click(await button('Download PDF'));
    expect(await screen.findByRole('alert')).toHaveTextContent(words);
    expect(saveDownload).not.toHaveBeenCalled();
    // the message was about that list: with other filters it is gone
    await userEvent.selectOptions(screen.getByLabelText('Overdue by'), 'OVER_90');
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument());
  });
});
