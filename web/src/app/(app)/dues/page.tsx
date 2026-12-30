import { linkFilters, type LinkParams } from '@hsp/shared/links';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { DuesListScreen } from '@/components/payments/DuesListScreen';

/** S-27: pending dues of all flats (DUES_VIEW); the address sets the first filters, e.g. from "Overdue" on the dashboard (F-012 AC-6.2). */
export default async function Page({ searchParams }: { searchParams: Promise<LinkParams> }) {
  const initial = linkFilters.dues(await searchParams);
  return (
    <RequirePermission permission="DUES_VIEW">
      <DuesListScreen key={JSON.stringify(initial)} initial={initial} />
    </RequirePermission>
  );
}
