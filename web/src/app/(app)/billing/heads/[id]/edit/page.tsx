import { RequirePermission } from '@/components/layout/RequirePermission';
import { ChargeHeadFormScreen } from '@/components/billing/ChargeHeadFormScreen';

/** S-21: change a charge head (BILLING_MANAGE). */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="BILLING_MANAGE">
      <ChargeHeadFormScreen id={id} />
    </RequirePermission>
  );
}
