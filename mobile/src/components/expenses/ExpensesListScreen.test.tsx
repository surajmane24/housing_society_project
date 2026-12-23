import { currentMonthIst, formatMonth } from '@hsp/shared/format';
import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { renderApp } from '@/test/renderApp';
import { fakeServer, json, ME, problem } from '@/test/server';
import { EXPENSE_ID, expenseItem, viewer } from './expenseTestData';
import { ExpensesListScreen } from './ExpensesListScreen';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));

const NOW = currentMonthIst();
const page = (items: unknown[], countedTotal = '12500.00') => ({
  items,
  page: 0,
  size: 20,
  totalItems: items.length,
  countedTotal,
});
const server = (list: () => Response = () => json(page([expenseItem()]))) =>
  fakeServer({ 'GET /api/v1/me': () => json(viewer), 'GET /api/v1/expenses': list });
const queries = (s: ReturnType<typeof server>) =>
  ((s.fetch as unknown as jest.Mock).mock.calls as [Request][])
    .map(([r]) => new URL(r.url))
    .filter((u) => u.pathname === '/api/v1/expenses')
    .map((u) => Object.fromEntries(u.searchParams.entries()));

describe('expenses on the phone (S-45; F-007 AC-3.1 to 3.3, 3.5)', () => {
  it('opens with the current month, shows every value of a row and the counted total, and opens an expense', async () => {
    const s = server(() => json(page([expenseItem(), expenseItem({ id: 'e2', status: 'REJECTED', vendor: '=1+1' })])));
    await renderApp(<ExpensesListScreen />, { fetch: s.fetch });
    await screen.findByText('Sharma Electricals');
    expect(queries(s)[0]).toEqual({ month: NOW, sort: 'expenseDate,desc', size: '20' });
    expect(screen.getAllByText('23-Dec-2026 · Repairs and maintenance')).toHaveLength(2);
    expect(screen.getAllByText('Pump motor, B wing')).toHaveLength(2);
    expect(screen.getAllByText('₹12,500.00')).toHaveLength(2);
    expect(screen.getAllByText('Files: 2')).toHaveLength(2);
    expect(screen.getByText('=1+1')).toBeTruthy();
    expect(screen.getAllByTestId('expense-status').map((n) => n.props.children)).toEqual(['Recorded', 'Rejected']);
    expect(screen.getByTestId('expenses-summary').props.children).toBe('2 expenses · counted total ₹12,500.00');
    await fireEvent.press(screen.getByLabelText('Open the expense of 23-Dec-2026: Sharma Electricals'));
    expect(mockPush).toHaveBeenCalledWith(`/expenses/${EXPENSE_ID}`);
    expect(screen.queryByText('New expense')).toBeNull();
  });

  it('filters by all months, status and category, sorts by amount, and searches from 2 characters on', async () => {
    const s = server();
    await renderApp(<ExpensesListScreen />, { fetch: s.fetch });
    await screen.findByText('Sharma Electricals');
    await fireEvent.press(screen.getByTestId('filter-month-all'));
    await fireEvent.press(screen.getByTestId('filter-status-WAITING_APPROVAL'));
    await fireEvent.press(screen.getByTestId('filter-category-WATER'));
    await fireEvent.press(screen.getByTestId('sort-amount'));
    await waitFor(() =>
      expect(queries(s).at(-1)).toEqual({
        status: 'WAITING_APPROVAL',
        category: 'WATER',
        sort: expect.stringMatching(/^amount,/),
        size: '20',
      }),
    );
    await fireEvent.changeText(screen.getByTestId('search'), 'p');
    expect(await screen.findByTestId('search-hint')).toBeTruthy();
    await fireEvent.changeText(screen.getByTestId('search'), 'pump');
    await waitFor(() => expect(queries(s).at(-1)).toMatchObject({ search: 'pump' }));
    expect(queries(s).some((q) => q.search === 'p')).toBe(false);
  });

  it('says that the month is empty, and offers "Try again" after a failure', async () => {
    let answer: () => Response = () => problem(400, 'VALIDATION_FAILED');
    const s = server(() => answer());
    await renderApp(<ExpensesListScreen />, { fetch: s.fetch });
    expect(await screen.findByText('The expenses could not be loaded.')).toBeTruthy();
    answer = () => json(page([], '0.00'));
    await fireEvent.press(screen.getByTestId('list-retry'));
    expect(await screen.findByText(`No expenses in ${formatMonth(NOW)}`)).toBeTruthy();
  });

  it('a person without EXPENSES_VIEW has no access (AC-3.6)', async () => {
    const s = fakeServer({ 'GET /api/v1/me': () => json({ ...ME, permissions: ['PROFILE_OWN', 'BILLS_VIEW'] }) });
    await renderApp(
      <RequirePermission permission="EXPENSES_VIEW">
        <ExpensesListScreen />
      </RequirePermission>,
      { fetch: s.fetch },
    );
    expect((await screen.findByTestId('forbidden')).props.children).toBe('You do not have access');
    expect(s.count('GET /api/v1/expenses')).toBe(0);
  });
});

describe('what waits for my approval, on the phone (AC-6.8)', () => {
  it('is told above the list and shows all of them, of every month', async () => {
    const s = server(() => json({ ...page([]), waitingForMe: 2 }));
    await renderApp(<ExpensesListScreen />, { fetch: s.fetch });
    expect(await screen.findByText('2 expenses wait for your approval')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('filter-category-WATER'));
    await fireEvent.press(await screen.findByTestId('waiting-for-me'));
    await waitFor(() =>
      expect(queries(s).at(-1)).toEqual({ status: 'WAITING_APPROVAL', sort: 'expenseDate,desc', size: '20' }),
    );
  });

  it('nothing is told when nothing waits for me', async () => {
    await renderApp(<ExpensesListScreen />, {
      fetch: server(() => json({ ...page([expenseItem()]), waitingForMe: 0 })).fetch,
    });
    await screen.findByText('Sharma Electricals');
    expect(screen.queryByTestId('waiting-for-me')).toBeNull();
  });
});
