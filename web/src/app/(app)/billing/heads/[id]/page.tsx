import { RequirePermission } from '@/components/layout/RequirePermission';
import { ChargeHeadScreen } from '@/components/billing/ChargeHeadScreen';

/** S-21: one charge head (BILLING_MANAGE). */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="BILLING_MANAGE">
      <ChargeHeadScreen id={id} />
    </RequirePermission>
  );
}
