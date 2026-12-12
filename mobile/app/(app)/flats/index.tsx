import { RequirePermission } from '@/components/layout/RequirePermission';
import { FlatsListScreen } from '@/components/structure/FlatsListScreen';

export default function Flats() {
  return (
    <RequirePermission permission="FLATS_VIEW">
      <FlatsListScreen />
    </RequirePermission>
  );
}
