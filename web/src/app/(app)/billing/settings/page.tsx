import { RequirePermission } from '@/components/layout/RequirePermission';
import { BillingSettingsScreen } from '@/components/billing/BillingSettingsScreen';

/** S-19: the billing settings (BILLING_MANAGE). */
export default function Page() {
  return (
    <RequirePermission permission="BILLING_MANAGE">
      <BillingSettingsScreen />
    </RequirePermission>
  );
}
