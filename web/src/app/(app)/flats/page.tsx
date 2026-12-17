import { RequirePermission } from '@/components/layout/RequirePermission';
import { FlatsListScreen } from '@/components/structure/FlatsListScreen';

/** S-12: the flats of the society (FLATS_VIEW). */
export default function FlatsPage() {
  return (
    <RequirePermission permission="FLATS_VIEW">
      <FlatsListScreen />
    </RequirePermission>
  );
}
