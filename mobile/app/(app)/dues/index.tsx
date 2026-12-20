import { RequirePermission } from '@/components/layout/RequirePermission';
import { DuesListScreen } from '@/components/payments/DuesListScreen';

export default function Screen() {
  return (
    <RequirePermission permission="DUES_VIEW">
      <DuesListScreen />
    </RequirePermission>
  );
}
