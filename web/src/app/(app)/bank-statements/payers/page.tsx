import { RequirePermission } from '@/components/layout/RequirePermission';
import { RememberedPayersScreen } from '@/components/statements/RememberedPayersScreen';

/** S-67: who pays for which flat (PAYMENTS_MANAGE). */
export default function RememberedPayersPage() {
  return (
    <RequirePermission permission="PAYMENTS_MANAGE">
      <RememberedPayersScreen />
    </RequirePermission>
  );
}
