import { ExpenseSummaryScreen } from '@/components/expenses/ExpenseSummaryScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-48: what a month and its financial year cost (EXPENSES_VIEW). */
export default function Page() {
  return (
    <RequirePermission permission="EXPENSES_VIEW">
      <ExpenseSummaryScreen />
    </RequirePermission>
  );
}
