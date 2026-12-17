import { RequirePermission } from '@/components/layout/RequirePermission';
import { SocietyScreen } from '@/components/society/SocietyScreen';

export default function Society() {
  return (
    <RequirePermission permission="SOCIETY_VIEW">
      <SocietyScreen />
    </RequirePermission>
  );
}
