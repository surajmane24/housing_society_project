import { OpeningBalancesScreen } from '@/components/payments/OpeningBalancesScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-32: opening balances (DUES_VIEW to read, PAYMENTS_MANAGE to change). */
export default function Page() {
  return (
    <RequirePermission permission="DUES_VIEW">
      <OpeningBalancesScreen />
    </RequirePermission>
  );
}
