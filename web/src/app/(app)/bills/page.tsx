import { linkFilters, type LinkParams } from '@hsp/shared/links';
import { BillsListScreen } from '@/components/billing/BillsListScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-24: the bills of the society (BILLS_VIEW). The address sets the first filters: a month, a flat, a charge, or those of a figure of the dashboard. */
export default async function Page({ searchParams }: { searchParams: Promise<LinkParams> }) {
  const { month, flatId, chargeId, ...link } = linkFilters.bills(await searchParams);
  return (
    <RequirePermission permission="BILLS_VIEW">
      <BillsListScreen
        key={JSON.stringify([month, flatId, chargeId, link])}
        initialMonth={month}
        initialFlatId={flatId}
        initialChargeId={chargeId}
        link={link}
      />
    </RequirePermission>
  );
}
