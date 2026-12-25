import { RequirePermission } from '@/components/layout/RequirePermission';
import { AllNoticesScreen } from '@/components/notices/AllNoticesScreen';

/** S-52: the notices of every status (NOTICES_MANAGE). */
export default function Page() {
  return (
    <RequirePermission permission="NOTICES_MANAGE">
      <AllNoticesScreen />
    </RequirePermission>
  );
}
