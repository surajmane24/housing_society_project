import { ExpenseSettingsScreen } from '@/components/expenses/ExpenseSettingsScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-49: the approval setting (EXPENSES_VIEW); only a Society Admin can change it (EXPENSE_SETTINGS_MANAGE). */
export default function Page() {
  return (
    <RequirePermission permission="EXPENSES_VIEW">
      <ExpenseSettingsScreen />
    </RequirePermission>
  );
}
