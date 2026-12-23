import { OneTimeChargesScreen } from '@/components/billing/OneTimeChargesScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-42: the one-time charges of the society (BILLS_VIEW). */
export default function Page() {
  return (
    <RequirePermission permission="BILLS_VIEW">
      <OneTimeChargesScreen />
    </RequirePermission>
  );
}
