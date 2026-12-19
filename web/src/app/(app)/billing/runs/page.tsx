import { BillRunsScreen } from '@/components/billing/BillRunsScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-22: bill runs, preview and generate (BILLING_MANAGE). */
export default function Page() {
  return (
    <RequirePermission permission="BILLING_MANAGE">
      <BillRunsScreen />
    </RequirePermission>
  );
}
