import { BillRunScreen } from '@/components/billing/BillRunScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-23: one bill run (BILLS_VIEW). */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="BILLS_VIEW">
      <BillRunScreen id={id} />
    </RequirePermission>
  );
}
