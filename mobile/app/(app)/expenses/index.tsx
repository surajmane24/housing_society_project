import { ExpensesListScreen } from '@/components/expenses/ExpensesListScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

export default function Screen() {
  return (
    <RequirePermission permission="EXPENSES_VIEW">
      <ExpensesListScreen />
    </RequirePermission>
  );
}
