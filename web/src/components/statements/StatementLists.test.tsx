import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { AppShell } from '@/components/layout/AppShell';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { BankAccountsScreen } from './BankAccountsScreen';
import { BankStatementsScreen } from './BankStatementsScreen';
import { RememberedPayersScreen } from './RememberedPayersScreen';
import { HOSTILE, MAIN, SECOND, statement, statementPage, treasurer } from './statementTestData';

const LIST = 'GET /api/v1/bank-statements';
const ACCOUNTS = 'GET /api/v1/bank-accounts';
const me = { 'GET /api/v1/me': () => json(treasurer) };
const noteRows = () => screen.queryAllByTestId('note-row').map((r) => r.textContent);

describe('bank statements (S-63, US-10)', () => {
  const server = (items: unknown[], gaps: unknown[] = [], more = {}) =>
    fakeServer({
      ...me,
      [ACCOUNTS]: () => json({ items: [MAIN, SECOND] }),
      [LIST]: () => statementPage(items, gaps),
      ...more,
    });

  it('shows account, period, file, who and when, and the numbers of each upload (AC-10.1)', async () => {
    const s = server([statement(1)]);
    renderApp(<BankStatementsScreen />, { fetch: s.fetch });
    const row = (await screen.findByText('december.xlsx')).closest('tr')!;
    expect(row).toHaveTextContent('01-Dec-2026 to 31-Dec-2026');
    expect(row).toHaveTextContent('Saraswat current ··0001');
    expect(row).toHaveTextContent('december.xlsx');
    expect(row).toHaveTextContent('Asha Patil, 02-Jan-2027');
    expect(row).toHaveTextContent('₹1,23,456.50');
  });

  it('says between two statements which days none covers, once, at the later one of that account (AC-10.2)', async () => {
    const other = { bankAccount: { id: SECOND.id, name: SECOND.name, last4: SECOND.last4 } };
    const gap = { bankAccountId: MAIN.id, from: '2026-11-26', to: '2026-11-30' };
    const s = server([statement(1), statement(2, other), statement(3, { periodTo: '2026-12-15' })], [gap]);
    renderApp(<BankStatementsScreen />, { fetch: s.fetch });
    await screen.findByTestId('note-row');
    expect(noteRows()).toEqual([
      'Saraswat current ··0001: No lines between 26-Nov-2026 and 30-Nov-2026. Check that no statement is missing.',
    ]);
  });

  it('filters by account on the server', async () => {
    const asked: string[] = [];
    const s = server([statement(1)], [], {
      [LIST]: (request: Request) => {
        asked.push(new URL(request.url).search);
        return statementPage([]);
      },
    });
    renderApp(<BankStatementsScreen />, { fetch: s.fetch });
    await screen.findByText(/No statement uploaded yet/);
    await userEvent.selectOptions(await screen.findByLabelText('Bank account'), SECOND.id);
    expect(await screen.findByText('No statement of this bank account.')).toBeInTheDocument();
    expect(asked.at(-1)).toContain(`bankAccountId=${SECOND.id}`);
  });

  it('asks before it deletes, and offers it only while no line is recorded (AC-10.3)', async () => {
    const recorded = statement(2, { counts: { ...statement(1).counts, recorded: 4 }, periodFrom: '2026-10-01' });
    let version = '';
    const s = server([statement(1), recorded], [], {
      [`DELETE /api/v1/bank-statements/${statement(1).id}`]: (request: Request) => {
        version = new URL(request.url).search;
        return problem(409, 'STATEMENT_HAS_RECORDED_LINES', { detail: 'Payments were recorded from it.' });
      },
    });
    renderApp(<BankStatementsScreen />, { fetch: s.fetch });
    await screen.findByText('01-Oct-2026');
    const buttons = screen.getAllByRole('button', { name: /^Delete/ });
    expect(buttons).toHaveLength(1);
    await userEvent.click(buttons[0]!);
    const dialog = screen.getByRole('alertdialog');
    expect(dialog).toHaveTextContent('with its 12 lines');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Delete statement' }));
    expect(await screen.findByText('Payments were recorded from it.')).toBeInTheDocument();
    expect(version).toBe('?version=4');
  });

  it('a failed read has its text and can be tried again', async () => {
    const s = server([], [], { [LIST]: () => problem(403, 'FORBIDDEN') });
    renderApp(<BankStatementsScreen />, { fetch: s.fetch });
    expect(await screen.findByText('The bank statements could not be loaded.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });
});

describe('bank accounts (S-66, US-1)', () => {
  it('adds an account; a name that exists is said at the name (AC-1.1, AC-1.2)', async () => {
    const s = fakeServer({
      ...me,
      [ACCOUNTS]: () => json({ items: [] }),
      'POST /api/v1/bank-accounts': () =>
        problem(409, 'BANK_ACCOUNT_NAME_USED', {
          fieldErrors: [{ field: 'name', messageKey: 'validation.duplicate', message: 'x' }],
        }),
    });
    renderApp(<BankAccountsScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Add bank account' }));
    await userEvent.type(screen.getByLabelText('Short name'), 'Saraswat current');
    await userEvent.type(screen.getByLabelText(/Last 4 digits/), '12');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText(/Enter exactly the last 4 digits/)).toBeInTheDocument();
    expect(s.count('POST /api/v1/bank-accounts')).toBe(0);
    await userEvent.type(screen.getByLabelText(/Last 4 digits/), '34567'); // the field takes no more than 4
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('This value is already used')).toBeInTheDocument();
    expect(s.calls.find((c) => c.key === 'POST /api/v1/bank-accounts')!.body).toEqual({
      name: 'Saraswat current',
      last4: '1234',
    });
  });

  it('an account with statements can only be switched off, one without can be deleted (AC-1.3)', async () => {
    const s = fakeServer({
      ...me,
      [ACCOUNTS]: () => json({ items: [MAIN, SECOND] }),
      [`PUT /api/v1/bank-accounts/${SECOND.id}`]: () => json({ ...SECOND, active: false }),
    });
    renderApp(<BankAccountsScreen />, { fetch: s.fetch });
    expect(await screen.findByRole('button', { name: 'Delete: Saraswat current' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Delete: Sinking fund' })).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Switch off: Sinking fund' }));
    await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Switch off' }));
    await waitFor(() => expect(s.count(`PUT /api/v1/bank-accounts/${SECOND.id}`)).toBe(1));
    expect(s.calls.find((c) => c.key.startsWith('PUT'))!.body).toEqual({
      name: 'Sinking fund',
      last4: '0002',
      active: false,
      version: 1,
    });
  });
});

describe('remembered payers (S-67, AC-8.5)', () => {
  const payer = (n: number, extra = {}) => ({
    id: `00000000-0000-4000-8000-0000000000${n}`,
    kind: 'UPI_ID',
    payer: 'madeup.payer@upi',
    flat: { id: MAIN.id, label: 'A-101' },
    lastUsedOn: '2026-12-05',
    sure: true,
    version: 2,
    ...extra,
  });
  const PAYERS = 'GET /api/v1/remembered-payers';
  const page = (items: unknown[]) => json({ items, page: 0, size: 20, totalItems: items.length });

  it('shows payer, flat, last use and how sure, the payer as plain text', async () => {
    const s = fakeServer({ ...me, [PAYERS]: () => page([payer(41), payer(42, { payer: HOSTILE, sure: false })]) });
    renderApp(<RememberedPayersScreen />, { fetch: s.fetch });
    const row = (await screen.findByText('madeup.payer@upi')).closest('tr')!;
    expect(row).toHaveTextContent('A-101');
    expect(row).toHaveTextContent('05-Dec-2026');
    expect(row).toHaveTextContent('Sure');
    expect(screen.getByText(HOSTILE).closest('tr')).toHaveTextContent('Only a hint');
    expect(within(screen.getByRole('table')).queryByRole('link')).not.toBeInTheDocument();
  });

  it('searches, and forgets a payer after the question', async () => {
    const asked: string[] = [];
    const s = fakeServer({
      ...me,
      [PAYERS]: (request) => {
        asked.push(new URL(request.url).search);
        return page([payer(41)]);
      },
      [`DELETE /api/v1/remembered-payers/${payer(41).id}`]: () => new Response(null, { status: 204 }),
    });
    renderApp(<RememberedPayersScreen />, { fetch: s.fetch });
    await userEvent.type(await screen.findByLabelText('Search'), 'madeup');
    await waitFor(() => expect(asked.at(-1)).toContain('search=madeup'));
    const before = asked.length;
    await userEvent.click(await screen.findByRole('button', { name: 'Delete A-101' }));
    expect(screen.getByRole('alertdialog')).toHaveTextContent('for A-101 until the next recorded line');
    await userEvent.click(screen.getByRole('button', { name: 'Forget payer' }));
    await waitFor(() => expect(asked.length).toBeGreaterThan(before));
  });
});

describe('menu (AC-10.4)', () => {
  const menu = (permissions: string[], openLines: number) => {
    const s = fakeServer({
      'GET /api/v1/me': () => json({ ...treasurer, permissions }),
      'GET /api/v1/bank-statements/open-count': () => json({ openLines }),
    });
    renderApp(<AppShell>page</AppShell>, { fetch: s.fetch });
    return s;
  };

  it('shows the number of open lines', async () => {
    menu(['PAYMENTS_MANAGE'], 120);
    expect(await screen.findByRole('link', { name: 'Bank statements (120 lines still open)' })).toBeInTheDocument();
    expect(screen.getByTestId('open-lines')).toHaveTextContent('99+');
  });

  it('shows no number when nothing is open', async () => {
    const s = menu(['PAYMENTS_MANAGE'], 0);
    await waitFor(() => expect(s.count('GET /api/v1/bank-statements/open-count')).toBe(1));
    expect(screen.getByRole('link', { name: 'Bank statements' })).toBeInTheDocument();
    expect(screen.queryByTestId('open-lines')).not.toBeInTheDocument();
  });

  it('neither shows the item nor asks for the number without the permission', async () => {
    const s = menu(['BILLS_VIEW', 'DUES_VIEW'], 5);
    await screen.findByRole('link', { name: 'Billing' });
    expect(screen.queryByRole('link', { name: /Bank statements/ })).not.toBeInTheDocument();
    expect(s.count('GET /api/v1/bank-statements/open-count')).toBe(0);
  });
});
