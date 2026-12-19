import { BillScreen } from '@/components/billing/BillScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-25: one bill (BILLS_VIEW). */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="BILLS_VIEW">
      <BillScreen id={id} />
    </RequirePermission>
  );
}
