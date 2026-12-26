import { currentMonthIst, financialYearOf, formatMonth } from '@hsp/shared/format';
import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { admin, EXPENSE_ID, expenseItem } from './expenseTestData';
import { ExpensesListScreen } from './ExpensesListScreen';

const NOW = currentMonthIst();
const page = (items: unknown[], countedTotal = '12500.00') => ({
  items,
  page: 0,
  size: 20,
  totalItems: items.length,
  countedTotal,
});
const server = (list: () => Response = () => json(page([expenseItem()])), me: object = admin) =>
  fakeServer({ 'GET /api/v1/me': () => json(me), 'GET /api/v1/expenses': list });
const queries = (s: { fetch: unknown }) =>
  (s.fetch as { mock: { calls: [Request][] } }).mock.calls
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === '/api/v1/expenses')
    .map((u) => u.searchParams);

describe('expenses list (S-45; F-007 AC-3.1 to 3.3, 3.5)', () => {
  it('opens with the current month, newest first, and shows every column and the counted total', async () => {
    const s = server(() =>
      json(
        page([expenseItem(), expenseItem({ id: 'e2', status: 'CANCELLED', vendor: '<b>x</b>', amount: '5' as never })]),
      ),
    );
    renderApp(<ExpensesListScreen />, { fetch: s.fetch });
    expect(
      await screen.findByRole('link', { name: 'Open the expense of 23-Dec-2026: Sharma Electricals' }),
    ).toHaveAttribute('href', `/expenses/${EXPENSE_ID}`);
    expect(Object.fromEntries(queries(s)[0]!)).toEqual({ month: NOW, sort: 'expenseDate,desc', size: '20' });
    const headers = screen.getAllByRole('columnheader').map((h) => h.textContent?.replace(/[▲▼]/, ''));
    expect(headers).toEqual(['Expense date', 'Category', 'Paid to', 'Description', 'Amount', 'Status', 'Files']);
    for (const text of ['Repairs and maintenance', 'Pump motor, B wing', '₹12,500.00', 'Recorded', '<b>x</b>'])
      expect(screen.getAllByText(text).length).toBeGreaterThan(0);
    expect(screen.getByTestId('expenses-summary')).toHaveTextContent('2 expenses · counted total ₹12,500.00');
  });

  it('one expense is not "1 expenses"', async () => {
    renderApp(<ExpensesListScreen />, { fetch: server().fetch });
    expect(await screen.findByTestId('expenses-summary')).toHaveTextContent('1 expense · counted total ₹12,500.00');
  });

  it('filters by month, category and status, sorts by amount and goes back to the current month', async () => {
    const s = server(() => json(page([])));
    renderApp(<ExpensesListScreen />, { fetch: s.fetch });
    expect(await screen.findByText(`No expenses in ${formatMonth(NOW)}`)).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Month'), 'All months');
    await waitFor(() => expect(queries(s).at(-1)!.has('month')).toBe(false));
    await userEvent.selectOptions(screen.getByLabelText('Category'), 'Water');
    await userEvent.selectOptions(screen.getByLabelText('Status'), 'Waiting for approval');
    await waitFor(() => expect(queries(s).at(-1)!.get('status')).toBe('WAITING_APPROVAL'));
    expect(queries(s).at(-1)!.get('category')).toBe('WATER');
    expect(await screen.findByText('No expense fits these filters.')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Clear filters' }));
    await waitFor(() => expect(screen.getByLabelText('Month')).toHaveValue(NOW));
    expect(screen.getByLabelText('Category')).toHaveValue('');
  });

  it('a month or a financial year, never both (F-012 AC-10.3, Q23)', async () => {
    const s = server(() => json(page([]))); // the button that clears is offered on an empty list
    renderApp(<ExpensesListScreen />, { fetch: s.fetch });
    const year = financialYearOf(NOW);
    const last = () => queries(s).at(-1)!;
    await userEvent.selectOptions(await screen.findByLabelText('Financial year'), year);
    await waitFor(() => expect(last().get('financialYear')).toBe(year));
    expect(last().has('month')).toBe(false);
    expect(screen.getByLabelText('Month')).toHaveValue('');
    await userEvent.selectOptions(screen.getByLabelText('Month'), NOW);
    await waitFor(() => expect(last().get('month')).toBe(NOW));
    expect(last().has('financialYear')).toBe(false);
    expect(screen.getByLabelText('Financial year')).toHaveValue('');
    expect(queries(s).filter((q) => q.has('month') && q.has('financialYear'))).toEqual([]);
    await userEvent.selectOptions(screen.getByLabelText('Financial year'), year);
    await userEvent.click(await screen.findByRole('button', { name: 'Clear filters' }));
    await waitFor(() => expect(screen.getByLabelText('Month')).toHaveValue(NOW));
    expect(screen.getByLabelText('Financial year')).toHaveValue('');
  });

  it('sorts by amount', async () => {
    const s = server();
    renderApp(<ExpensesListScreen />, { fetch: s.fetch });
    await userEvent.click(await screen.findByRole('button', { name: 'Sort by Amount' }));
    await waitFor(() => expect(queries(s).at(-1)!.get('sort')).toMatch(/^amount,/));
  });

  it('a row of the summary opens the counted expenses of its month and category (AC-7.4)', async () => {
    const s = server();
    renderApp(<ExpensesListScreen initial={{ month: '2026-01', category: 'WATER', status: 'COUNTED' }} />, {
      fetch: s.fetch,
    });
    await screen.findByTestId('expenses-summary');
    const query = queries(s)[0]!;
    expect([query.get('month'), query.get('category'), query.getAll('status')]).toEqual([
      '2026-01',
      'WATER',
      ['RECORDED', 'APPROVED'],
    ]);
    expect(screen.getByLabelText('Status')).toHaveValue('COUNTED');
  });

  it('searches from 2 characters on and says so before (AC-3.3)', async () => {
    const s = server();
    renderApp(<ExpensesListScreen />, { fetch: s.fetch });
    await screen.findByTestId('expenses-summary');
    await userEvent.type(screen.getByLabelText('Search'), '%');
    expect(await screen.findByText('Type 2 to 100 characters to search.')).toBeInTheDocument();
    expect(queries(s)).toHaveLength(1);
    await userEvent.type(screen.getByLabelText('Search'), '_x');
    await waitFor(() => expect(queries(s).at(-1)!.get('search')).toBe('%_x'));
    expect(screen.queryByText('Type 2 to 100 characters to search.')).not.toBeInTheDocument();
  });

  it('a failure has "Try again"', async () => {
    let broken = true;
    const s = server(() => (broken ? problem(400, 'VALIDATION_FAILED') : json(page([expenseItem()]))));
    renderApp(<ExpensesListScreen />, { fetch: s.fetch });
    expect(await screen.findByText('The expenses could not be loaded.')).toBeInTheDocument();
    broken = false;
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByTestId('expenses-summary')).toBeInTheDocument();
  });

  it('"New expense" needs EXPENSES_MANAGE', async () => {
    const { unmount } = renderApp(<ExpensesListScreen />, { fetch: server().fetch });
    expect(await screen.findByRole('link', { name: 'New expense' })).toHaveAttribute('href', '/expenses/new');
    expect(screen.getByRole('link', { name: 'Summary' })).toHaveAttribute('href', '/expenses/summary');
    unmount();
    renderApp(<ExpensesListScreen />, {
      fetch: server(undefined, { ...admin, permissions: ['EXPENSES_VIEW'] }).fetch,
    });
    await screen.findByTestId('expenses-summary');
    expect(screen.queryByRole('link', { name: 'New expense' })).not.toBeInTheDocument();
  });
});

describe('what waits for my approval (AC-6.8)', () => {
  it.each([
    [2, '2 expenses wait for your approval'],
    [1, '1 expense waits for your approval'],
  ])('%i: is told above the list, also when this month has none, and leads to all of them', async (count, words) => {
    const s = server(() => json({ ...page([]), waitingForMe: count }));
    renderApp(<ExpensesListScreen />, { fetch: s.fetch });
    const banner = await screen.findByTestId('waiting-for-me');
    expect(banner).toHaveTextContent(words);
    expect(banner).toHaveAttribute('href', '/expenses?month=all&status=WAITING_APPROVAL');
    await userEvent.selectOptions(screen.getByLabelText('Category'), 'Water');
    await userEvent.click(await screen.findByTestId('waiting-for-me'));
    await waitFor(() =>
      expect(Object.fromEntries(queries(s).at(-1)!)).toEqual({
        status: 'WAITING_APPROVAL',
        sort: 'expenseDate,desc',
        size: '20',
      }),
    );
  });

  it('nothing is told when nothing waits for me', async () => {
    renderApp(<ExpensesListScreen />, {
      fetch: server(() => json({ ...page([expenseItem()]), waitingForMe: 0 })).fetch,
    });
    await screen.findByTestId('expenses-summary');
    expect(screen.queryByTestId('waiting-for-me')).not.toBeInTheDocument();
  });
});
