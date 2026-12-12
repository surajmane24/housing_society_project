import { RequirePermission } from '@/components/layout/RequirePermission';
import { WingsScreen } from '@/components/structure/WingsScreen';

/** S-11: the wings of the society (FLATS_VIEW). */
export default function WingsPage() {
  return (
    <RequirePermission permission="FLATS_VIEW">
      <WingsScreen />
    </RequirePermission>
  );
}
