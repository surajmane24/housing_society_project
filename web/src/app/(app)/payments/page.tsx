import { linkFilters, type LinkParams } from '@hsp/shared/links';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { PaymentsListScreen } from '@/components/payments/PaymentsListScreen';

/** S-30: all payments (DUES_VIEW); the address sets the first filters, e.g. from "Received" on the dashboard (F-012 AC-3.9). */
export default async function Page({ searchParams }: { searchParams: Promise<LinkParams> }) {
  const initial = linkFilters.payments(await searchParams);
  return (
    <RequirePermission permission="DUES_VIEW">
      <PaymentsListScreen key={JSON.stringify(initial)} initial={initial} />
    </RequirePermission>
  );
}
