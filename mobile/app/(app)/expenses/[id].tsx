import { useLocalSearchParams } from 'expo-router';
import { ExpenseScreen } from '@/components/expenses/ExpenseScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

export default function Screen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return (
    <RequirePermission permission="EXPENSES_VIEW">
      <ExpenseScreen id={String(id)} />
    </RequirePermission>
  );
}
