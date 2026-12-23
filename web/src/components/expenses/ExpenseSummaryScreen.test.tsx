import { currentMonthIst } from '@hsp/shared/format';
import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer, json, problem, renderApp } from '@/test/renderApp';
import { admin } from './expenseTestData';
import { ExpenseSummaryScreen } from './ExpenseSummaryScreen';

const YEAR = Array.from({ length: 12 }, (_, i) => ({
  month: `${2026 + Math.floor((i + 3) / 12)}-${String(((i + 3) % 12) + 1).padStart(2, '0')}`,
  amount: i === 8 ? '63450.75' : '0.00',
}));
const december = {
  month: '2026-12',
  rows: [
    { category: 'ELECTRICITY', count: 2, amount: '18450.75' },
    { category: 'SECURITY', count: 1, amount: '45000.00' },
  ],
  total: { count: 3, amount: '63450.75' },
  waiting: { count: 1, amount: '12500.00' },
  financialYear: { label: '2026-27', months: YEAR, total: '63450.75' },
};
const server = (answer: (month: string) => Response) =>
  fakeServer({
    'GET /api/v1/me': () => json(admin),
    'GET /api/v1/expense-summary': (r) => answer(new URL(r.url).searchParams.get('month')!),
  });

describe('expense summary (S-48; F-007 US-7)', () => {
  it('shows the figures of the month, the total, what waits and the financial year', async () => {
    const asked: string[] = [];
    renderApp(<ExpenseSummaryScreen />, { fetch: server((m) => (asked.push(m), json(december))).fetch });
    const rows = within(await screen.findByTestId('summary-categories')).getAllByRole('row');
    expect(asked).toEqual([currentMonthIst()]);
    expect(rows.map((r) => r.textContent)).toEqual([
      'CategoryExpensesAmount',
      'Electricity2₹18,450.75',
      'Security1₹45,000.00',
      'Total3₹63,450.75',
    ]);
    expect(screen.getByTestId('summary-waiting')).toHaveTextContent(
      'Waiting for approval: 1, ₹12,500.00 (not in the total)',
    );
    const year = within(screen.getByTestId('summary-year')).getAllByRole('row');
    expect(year).toHaveLength(14);
    expect(year[1]).toHaveTextContent('April 2026₹0.00');
    expect(year[12]).toHaveTextContent('March 2027₹0.00');
    expect(screen.getByTestId('summary-year-total')).toHaveTextContent('₹63,450.75');
    expect(screen.getByText('Financial year 2026-27')).toBeInTheDocument();
  });

  it('a category opens the list with the month, the category and the counted statuses (AC-7.4)', async () => {
    renderApp(<ExpenseSummaryScreen />, { fetch: server(() => json(december)).fetch });
    expect(await screen.findByRole('link', { name: 'Show the expenses of Electricity' })).toHaveAttribute(
      'href',
      '/expenses?month=2026-12&category=ELECTRICITY&status=COUNTED',
    );
  });

  it('another month without expenses says so, and nothing waits (AC-7.7)', async () => {
    const empty = { ...december, month: '2026-01', rows: [], waiting: { count: 0, amount: '0.00' } };
    renderApp(<ExpenseSummaryScreen />, {
      fetch: server((m) => json(m === '2026-01' ? empty : december)).fetch,
    });
    await screen.findByTestId('summary-categories');
    await userEvent.selectOptions(screen.getByLabelText('Month'), 'January 2026');
    expect(await screen.findByText('No expenses in January 2026')).toBeInTheDocument();
    expect(screen.queryByTestId('summary-waiting')).not.toBeInTheDocument();
    expect(screen.getByTestId('summary-year')).toBeInTheDocument();
  });

  it('a failure has "Try again"', async () => {
    let broken = true;
    renderApp(<ExpenseSummaryScreen />, {
      fetch: server(() => (broken ? problem(403, 'ACCESS_DENIED') : json(december))).fetch,
    });
    expect(await screen.findByText('The summary could not be loaded.')).toBeInTheDocument();
    broken = false;
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
    await waitFor(() => expect(screen.getByTestId('summary-total')).toBeInTheDocument());
  });
});
