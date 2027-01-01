import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { router } from '@/test/navigation';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { account, HOSTILE, MAIN, preview, SECOND, statement, treasurer } from './statementTestData';
import { UploadStatementScreen } from './UploadStatementScreen';

const PREVIEW = 'POST /api/v1/bank-statements/preview';
const ROWS = 'POST /api/v1/bank-statements/preview-rows';
const SAVE = 'POST /api/v1/bank-statements';
const csv = (content = 'a,b') => new File([content], 'december.csv', { type: 'text/csv' });
type Routes = Parameters<typeof fakeServer>[0];

function open(accounts: unknown[], routes: Routes = {}) {
  const s = fakeServer({
    'GET /api/v1/me': () => json(treasurer),
    'GET /api/v1/bank-accounts': () => json({ items: accounts }),
    [PREVIEW]: () => json(preview()),
    [ROWS]: () => json({ lines: [{ rowNumber: 1, date: '2026-12-01', text: 'other column', moneyIn: '13500.00' }] }),
    [SAVE]: () => json(statement(1), 201),
    ...routes,
  });
  renderApp(<UploadStatementScreen />, { fetch: s.fetch });
  return s;
}
const fileInput = () => screen.findByLabelText(/Statement from the bank/);
const upload = async (file = csv()) => userEvent.upload(await fileInput(), file);
const use = () => userEvent.click(screen.getByRole('button', { name: 'Use these columns' }));
const go = () => screen.findByRole('button', { name: 'Continue' });

describe('upload of a statement (S-64, US-2 to US-4)', () => {
  it('has the only account in use chosen already (AC-1.4) and does not offer one that is switched off', async () => {
    open([MAIN, account(3, 'Old account', { active: false })]);
    expect(await screen.findByLabelText('Bank account')).toHaveValue(MAIN.id);
    expect(screen.queryByText(/Old account/)).not.toBeInTheDocument();
    expect(await fileInput()).toBeEnabled();
  });

  it('asks for the account first when there are more', async () => {
    open([MAIN, SECOND]);
    expect(await fileInput()).toBeDisabled();
    await userEvent.selectOptions(screen.getByLabelText('Bank account'), SECOND.id);
    expect(await fileInput()).toBeEnabled();
  });

  it('leads to the bank accounts when none is in use', async () => {
    open([]);
    expect(await screen.findByText(/no bank account in use/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Bank accounts' })).toHaveAttribute('href', '/bank-statements/accounts');
  });

  it('first time: shows the columns with the first lines, then the figures, and saves only after "Continue" (AC-2.1, AC-3.1)', async () => {
    const s = open([MAIN]);
    await upload();
    expect(await screen.findByLabelText('Money in')).toHaveValue('3');
    expect(screen.getByLabelText('Date')).toHaveDisplayValue('A: Txn Date');
    expect(screen.queryByRole('button', { name: 'Continue' })).not.toBeInTheDocument();
    await use();
    const figures = await screen.findByTestId('read-figures');
    expect(within(figures).getByText('12 lines, ₹1,23,456.50')).toBeInTheDocument();
    expect(within(figures).getByText('Skipped: No date')).toBeInTheDocument();
    expect(within(figures).getByText('3 (rows 8, 19, 25)')).toBeInTheDocument();
    expect(screen.getByText('2 lines were already known and are not added again.')).toBeInTheDocument();
    expect(s.count(PREVIEW)).toBe(1); // nothing was changed, so the file is not read again
    expect(s.count(SAVE)).toBe(0);
    await userEvent.click(await go());
    await waitFor(() => expect(router.replace).toHaveBeenCalledWith(`/bank-statements/${statement(1).id}`));
    expect(s.count(SAVE)).toBe(1);
  });

  it('shows a text of the bank as plain text, never as a link or HTML (AC-11.7)', async () => {
    open([MAIN]);
    await upload();
    const sample = await screen.findByRole('region', { name: 'The first lines, as HSP reads them' });
    expect((await within(sample).findAllByText(HOSTILE)).length).toBeGreaterThan(0);
    expect(within(sample).queryByRole('link')).not.toBeInTheDocument();
    expect(document.querySelector('script')).toBeNull();
    expect(within(sample).getByText('Total row')).toBeInTheDocument();
  });

  it('a changed column reads the first lines again at once, without the file, and the whole file when it is used (AC-2.3)', async () => {
    const s = open([MAIN]);
    await upload();
    await userEvent.selectOptions(await screen.findByLabelText('Money in'), '4');
    await userEvent.selectOptions(screen.getByLabelText('Balance'), '');
    const other = await screen.findAllByText('other column');
    expect(other.length).toBeGreaterThan(0);
    expect(screen.getAllByText('Row 6').length).toBeGreaterThan(0); // the number in the file, not in the request
    const asked = s.calls.filter((c) => c.key === ROWS).at(-1)!.body as {
      layout: { columns: object };
      rows: unknown[];
    };
    expect(asked.layout.columns).toMatchObject({ moneyIn: 4 });
    expect(asked.rows).toHaveLength(2);
    expect(s.count(PREVIEW)).toBe(1);
    await use();
    await waitFor(() => expect(s.count(PREVIEW)).toBe(2));
  });

  it('a missing or doubled column is said at its field and nothing is sent', async () => {
    const s = open([MAIN]);
    await upload();
    await userEvent.selectOptions(await screen.findByLabelText('Balance'), '3');
    expect(screen.getByText('This column is chosen twice')).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Balance'), '');
    await userEvent.selectOptions(screen.getByLabelText('Date'), '');
    await use();
    expect(screen.getByLabelText('Date')).toHaveAccessibleDescription('This field is required');
    expect(screen.getByText('The lines are shown when the columns are complete.')).toBeInTheDocument();
    expect(s.count(PREVIEW)).toBe(1);
  });

  it('one amount column with Dr or Cr: other fields, none of the old form left (AC-2.4)', async () => {
    const s = open([MAIN]);
    await upload();
    await userEvent.selectOptions(await screen.findByLabelText('How the amounts stand in the file'), [
      'ONE_COLUMN_DRCR_COLUMN',
    ]);
    expect(screen.queryByLabelText('Money in')).not.toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Amount'), '3');
    await userEvent.selectOptions(screen.getByLabelText('Dr or Cr'), '2');
    await waitFor(() => expect(s.count(ROWS)).toBe(1));
    const { layout } = s.calls.find((c) => c.key === ROWS)!.body as { layout: { columns: Record<string, unknown> } };
    expect(layout.columns).toEqual({ date: 0, text: 1, amount: 3, drCr: 2, balance: 4 });
  });

  it('the same headings as last time: the columns are skipped and can be opened (AC-2.5)', async () => {
    open([MAIN], { [PREVIEW]: () => json(preview({ layoutSource: 'REMEMBERED' })) });
    await upload();
    expect(await go()).toBeEnabled();
    expect(screen.queryByLabelText('Money in')).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Change columns' }));
    expect(screen.getByLabelText('Money in')).toHaveValue('3');
    expect(screen.queryByRole('button', { name: 'Continue' })).not.toBeInTheDocument();
  });

  it('no heading row found: the person chooses the row, then the columns (AC-2.2)', async () => {
    const firstRows = [
      { rowNumber: 1, cells: ['Made-up Bank', '', ''] },
      { rowNumber: 3, cells: ['Tag', 'Was', 'Haben'] },
      { rowNumber: 4, cells: ['01/12/2026', 'rent', '100.00'] },
    ];
    const none = {
      layout: null,
      layoutSource: 'CHOOSE_ROW',
      headings: [],
      firstRows,
      sampleRows: [],
      sampleLines: [],
      counts: null,
    };
    const s = open([MAIN], { [PREVIEW]: () => json(preview(none)) });
    await upload();
    await userEvent.click(await screen.findByRole('button', { name: 'Choose row 3' }));
    expect(screen.getByLabelText('Date')).toHaveDisplayValue('Choose a column');
    await userEvent.selectOptions(screen.getByLabelText('Date'), '0');
    await userEvent.selectOptions(screen.getByLabelText('Bank text'), '1');
    await userEvent.selectOptions(screen.getByLabelText('Money in'), '2');
    await waitFor(() => expect(s.count(ROWS)).toBe(1));
    expect(s.calls.find((c) => c.key === ROWS)!.body).toEqual({
      layout: { headingRow: 3, amountForm: 'TWO_COLUMNS', columns: { date: 0, text: 1, moneyIn: 2 } },
      rows: [{ cells: ['01/12/2026', 'rent', '100.00'] }],
    });
    await userEvent.click(screen.getByRole('button', { name: 'Choose another row' }));
    expect(screen.getByRole('button', { name: 'Choose row 1' })).toBeInTheDocument();
  });

  it('a file that names another account needs a tick before "Continue" (AC-2.7)', async () => {
    const warnings = [{ code: 'ACCOUNT_DIGITS_DIFFER' }, { code: 'BALANCE_BREAK', rowNumber: 9 }];
    open([MAIN], { [PREVIEW]: () => json(preview({ layoutSource: 'REMEMBERED', warnings })) });
    await upload();
    expect(await screen.findByText(/not of the one ending in 0001/)).toBeInTheDocument();
    expect(screen.getByText(/does not add up at row 9/)).toBeInTheDocument();
    expect(await go()).toBeDisabled();
    await userEvent.click(screen.getByLabelText('The file belongs to Saraswat current.'));
    expect(await go()).toBeEnabled();
  });

  it('says beside the columns that references repeat', async () => {
    const warnings = [{ code: 'REFERENCE_REPEATS', count: 7 }];
    open([MAIN], { [PREVIEW]: () => json(preview({ warnings })) });
    await upload();
    expect(await screen.findByText(/7 lines share their reference with another line/)).toBeInTheDocument();
    expect(screen.getByLabelText('Reference')).toBeInTheDocument();
  });

  it('a refused file says what to do, its name is gone, and the next file works (AC-2.6)', async () => {
    let first = true;
    open([MAIN], {
      [PREVIEW]: () => {
        if (!first) return json(preview());
        first = false;
        return problem(400, 'STATEMENT_FILE_REFUSED', { reason: 'PDF', detail: 'A PDF cannot be read.' });
      },
    });
    await upload();
    expect(await screen.findByText('A PDF cannot be read.')).toBeInTheDocument();
    expect(screen.queryByText(/Chosen file/)).not.toBeInTheDocument();
    await upload();
    expect(await screen.findByLabelText('Money in')).toBeInTheDocument();
    expect(screen.queryByText('A PDF cannot be read.')).not.toBeInTheDocument();
  });

  it('an empty file is not sent', async () => {
    const s = open([MAIN]);
    await upload(csv(''));
    expect(await screen.findByText(/The file is empty/)).toBeInTheDocument();
    expect(s.count(PREVIEW)).toBe(0);
  });

  it('a refusal by a limit shows the time to wait', async () => {
    open([MAIN], {
      [PREVIEW]: () => problem(429, 'RATE_LIMITED', { limit: 'statement-file', retryAfterSeconds: 300 }),
    });
    await upload();
    expect(await screen.findByText('Too many requests. Please try again in 5 minutes.')).toBeInTheDocument();
  });

  it('the same press again after a broken connection keeps its key, so nothing is stored twice; another look makes a new one', async () => {
    const keys: (string | null)[] = [];
    let broken = true;
    open([MAIN], {
      [PREVIEW]: () => json(preview({ layoutSource: 'REMEMBERED' })),
      [SAVE]: (request) => {
        keys.push(request.headers.get('Idempotency-Key'));
        if (broken) throw new TypeError('Failed to fetch');
        return problem(409, 'STATEMENT_UPLOAD_BUSY', { detail: 'busy' });
      },
    });
    await upload();
    await userEvent.click(await go());
    await screen.findByRole('alert');
    broken = false;
    await userEvent.click(await go());
    expect(await screen.findByText('busy')).toBeInTheDocument();
    expect(keys[0]).toBeTruthy();
    expect(keys[1]).toBe(keys[0]);
    await upload();
    await userEvent.click(await go());
    await waitFor(() => expect(keys).toHaveLength(3));
    expect(keys[2]).not.toBe(keys[0]);
  });
});
