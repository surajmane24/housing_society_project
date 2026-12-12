import { RequirePermission } from '@/components/layout/RequirePermission';
import { WingsScreen } from '@/components/structure/WingsScreen';

export default function Wings() {
  return (
    <RequirePermission permission="FLATS_VIEW">
      <WingsScreen />
    </RequirePermission>
  );
}
