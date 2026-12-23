import { OneTimeChargeFormScreen } from '@/components/billing/OneTimeChargeFormScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-43: a new one-time charge (BILLING_MANAGE). */
export default function Page() {
  return (
    <RequirePermission permission="BILLING_MANAGE">
      <OneTimeChargeFormScreen />
    </RequirePermission>
  );
}
