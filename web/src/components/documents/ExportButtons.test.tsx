import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import CollectionsPage from '@/app/(app)/reports/collections-expenses/page';
import StatisticsPage from '@/app/(app)/reports/complaint-statistics/page';
import { DuesListScreen } from '@/components/payments/DuesListScreen';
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
