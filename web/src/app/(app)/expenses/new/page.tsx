import { ExpenseFormScreen } from '@/components/expenses/ExpenseFormScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-46: a new expense (EXPENSES_MANAGE). */
export default function Page() {
  return (
    <RequirePermission permission="EXPENSES_MANAGE">
      <ExpenseFormScreen />
    </RequirePermission>
  );
}
