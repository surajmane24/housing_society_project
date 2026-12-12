import { RequirePermission } from '@/components/layout/RequirePermission';
import { FlatScreen } from '@/components/structure/FlatScreen';

/** S-13: one flat (FLATS_VIEW). */
export default async function FlatPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="FLATS_VIEW">
      <FlatScreen id={id} />
    </RequirePermission>
  );
}
