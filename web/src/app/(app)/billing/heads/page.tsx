import { RequirePermission } from '@/components/layout/RequirePermission';
import { ChargeHeadsScreen } from '@/components/billing/ChargeHeadsScreen';

/** S-20: the charge heads (BILLING_MANAGE). */
export default function Page() {
  return (
    <RequirePermission permission="BILLING_MANAGE">
      <ChargeHeadsScreen />
    </RequirePermission>
  );
}
