import { RequirePermission } from '@/components/layout/RequirePermission';
import { ChargeHeadFormScreen } from '@/components/billing/ChargeHeadFormScreen';

/** S-21: add a charge head (BILLING_MANAGE). */
export default function Page() {
  return (
    <RequirePermission permission="BILLING_MANAGE">
      <ChargeHeadFormScreen />
    </RequirePermission>
  );
}
