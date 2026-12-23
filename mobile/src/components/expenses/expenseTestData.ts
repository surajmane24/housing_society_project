import type { ExpenseDetails, ExpenseListItem } from '@hsp/shared/api';
import { ME } from '@/test/server';

export const EXPENSE_ID = '00000000-0000-4000-8000-0000000007e1';
export const viewer = { ...ME, permissions: ['PROFILE_OWN', 'SESSION_OWN', 'EXPENSES_VIEW', 'EXPENSES_MANAGE'] };

export const expenseItem = (over: Partial<ExpenseListItem> = {}) => ({
  id: EXPENSE_ID,
  expenseDate: '2026-12-23',
  category: 'REPAIRS_MAINTENANCE',
  vendor: 'Sharma Electricals',
  description: 'Pump motor, B wing',
  amount: '12500.00',
  status: 'RECORDED',
  fileCount: 2,
  ...over,
});

export const expenseDetails = (over: Partial<ExpenseDetails> = {}) => ({
  id: EXPENSE_ID,
  expenseDate: '2026-12-23',
  category: 'REPAIRS_MAINTENANCE',
  vendor: 'Sharma Electricals',
  description: 'Pump motor, B wing',
  amount: '12500.00',
  paymentMode: 'UPI',
  status: 'RECORDED',
  counted: true,
  enteredBy: 'Asha Patil',
  enteredAt: '2026-12-23T05:30:00Z',
  files: [],
  allowed: { change: true, cancel: true, decide: false },
  version: 4,
  ...over,
});
