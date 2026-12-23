import { ExpenseFormScreen } from '@/components/expenses/ExpenseFormScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-46: change an expense (EXPENSES_MANAGE); the server says whether this one may be changed. */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="EXPENSES_MANAGE">
      <ExpenseFormScreen id={id} />
    </RequirePermission>
  );
}
