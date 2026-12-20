import { RequirePermission } from '@/components/layout/RequirePermission';
import { PaymentsListScreen } from '@/components/payments/PaymentsListScreen';

export default function Screen() {
  return (
    <RequirePermission permission="DUES_VIEW">
      <PaymentsListScreen />
    </RequirePermission>
  );
}
