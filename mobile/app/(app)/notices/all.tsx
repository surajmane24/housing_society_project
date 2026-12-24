import { RequirePermission } from '@/components/layout/RequirePermission';
import { AllNoticesScreen } from '@/components/notices/AllNoticesScreen';

export default function Screen() {
  return (
    <RequirePermission permission="NOTICES_MANAGE">
      <AllNoticesScreen />
    </RequirePermission>
  );
}
