import { RequirePermission } from '@/components/layout/RequirePermission';
import { SocietyScreen } from '@/components/society/SocietyScreen';

/** S-10: the society profile. Everybody who may see it (SOCIETY_VIEW); only a Society Admin changes it. */
export default function SocietyPage() {
  return (
    <RequirePermission permission="SOCIETY_VIEW">
      <SocietyScreen />
    </RequirePermission>
  );
}
