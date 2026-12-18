import { BillsListScreen } from '@/components/billing/BillsListScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

export default function Screen() {
  return (
    <RequirePermission permission="BILLS_VIEW">
      <BillsListScreen />
    </RequirePermission>
  );
}
