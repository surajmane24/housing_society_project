import { RequirePermission } from '@/components/layout/RequirePermission';
import { FlatFormScreen } from '@/components/structure/FlatFormScreen';

/** S-12 form: add a flat. Only a Society Admin (FLATS_EDIT). */
export default function NewFlatPage() {
  return (
    <RequirePermission permission="FLATS_EDIT">
      <FlatFormScreen />
    </RequirePermission>
  );
}
