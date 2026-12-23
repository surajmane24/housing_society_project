import { OneTimeChargeScreen } from '@/components/billing/OneTimeChargeScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-44: one one-time charge (BILLS_VIEW). */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="BILLS_VIEW">
      <OneTimeChargeScreen id={id} />
    </RequirePermission>
  );
}
