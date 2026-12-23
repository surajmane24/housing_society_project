import { ExpenseScreen } from '@/components/expenses/ExpenseScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-47: one expense (EXPENSES_VIEW). */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="EXPENSES_VIEW">
      <ExpenseScreen id={id} />
    </RequirePermission>
  );
}
