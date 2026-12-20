import { RequirePermission } from '@/components/layout/RequirePermission';
import { PaymentScreen } from '@/components/payments/PaymentScreen';

/** S-31: one payment as the committee sees it (DUES_VIEW). */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="DUES_VIEW">
      <PaymentScreen id={id} />
    </RequirePermission>
  );
}
