import { RequirePermission } from '@/components/layout/RequirePermission';
import { FlatFormScreen } from '@/components/structure/FlatFormScreen';

export default function NewFlat() {
  return (
    <RequirePermission permission="FLATS_EDIT">
      <FlatFormScreen />
    </RequirePermission>
  );
}
