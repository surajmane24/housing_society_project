import { RequirePermission } from '@/components/layout/RequirePermission';
import { PaymentsListScreen } from '@/components/payments/PaymentsListScreen';

/** S-30: all payments (DUES_VIEW). */
export default function Page() {
  return (
    <RequirePermission permission="DUES_VIEW">
      <PaymentsListScreen />
    </RequirePermission>
  );
}
