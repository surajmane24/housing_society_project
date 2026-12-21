import { RequirePermission } from '@/components/layout/RequirePermission';
import { RecordPaymentScreen } from '@/components/payments/RecordPaymentScreen';

/** S-29: record a payment for one flat (PAYMENTS_MANAGE). */
export default async function Page({ params }: { params: Promise<{ flatId: string }> }) {
  const { flatId } = await params;
  return (
    <RequirePermission permission="PAYMENTS_MANAGE">
      <RecordPaymentScreen flatId={flatId} />
    </RequirePermission>
  );
}
