import { linkFilters, type LinkParams } from '@hsp/shared/links';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { RecordPaymentScreen } from '@/components/payments/RecordPaymentScreen';

/** S-29: record a payment for one flat (PAYMENTS_MANAGE). */
export default async function Page({
  params,
  searchParams,
}: {
  params: Promise<{ flatId: string }>;
  searchParams: Promise<LinkParams>;
}) {
  const { flatId } = await params;
  const filled = linkFilters.recordPayment(await searchParams);
  return (
    <RequirePermission permission="PAYMENTS_MANAGE">
      <RecordPaymentScreen flatId={flatId} filled={filled} />
    </RequirePermission>
  );
}
