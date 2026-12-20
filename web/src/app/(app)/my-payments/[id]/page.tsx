import { RequirePermission } from '@/components/layout/RequirePermission';
import { PaymentScreen } from '@/components/payments/PaymentScreen';

/** S-31 for a resident: one of my payments (MY_DUES). No reverse button. */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="MY_DUES">
      <PaymentScreen id={id} scope="own" />
    </RequirePermission>
  );
}
