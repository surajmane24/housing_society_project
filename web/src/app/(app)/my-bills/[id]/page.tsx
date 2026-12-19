import { BillScreen } from '@/components/billing/BillScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-25 for a resident: one of my bills (MY_BILLS). No cancel button. */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="MY_BILLS">
      <BillScreen id={id} mode="mine" />
    </RequirePermission>
  );
}
