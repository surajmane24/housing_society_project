import { RequirePermission } from '@/components/layout/RequirePermission';
import { DuesListScreen } from '@/components/payments/DuesListScreen';

/** S-27: pending dues of all flats (DUES_VIEW). */
export default function Page() {
  return (
    <RequirePermission permission="DUES_VIEW">
      <DuesListScreen />
    </RequirePermission>
  );
}
