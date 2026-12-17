import { RequirePermission } from '@/components/layout/RequirePermission';
import { FlatFormScreen } from '@/components/structure/FlatFormScreen';

/** S-12 form: change a flat. Only a Society Admin (FLATS_EDIT). */
export default async function EditFlatPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="FLATS_EDIT">
      <FlatFormScreen id={id} />
    </RequirePermission>
  );
}
