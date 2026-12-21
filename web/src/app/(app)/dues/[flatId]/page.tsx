import { FlatAccountScreen } from '@/components/payments/FlatAccountScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-28: the account of one flat (DUES_VIEW). */
export default async function Page({ params }: { params: Promise<{ flatId: string }> }) {
  const { flatId } = await params;
  return (
    <RequirePermission permission="DUES_VIEW">
      <FlatAccountScreen flatId={flatId} />
    </RequirePermission>
  );
}
