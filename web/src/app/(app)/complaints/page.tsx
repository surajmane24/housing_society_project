import { linkFilters, type LinkParams } from '@hsp/shared/links';
import { AllComplaintsScreen } from '@/components/complaints/AllComplaintsScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-58: every complaint of the society (COMPLAINTS_MANAGE). `?pastTarget=true` comes from the weekly summary, `figure`, `category`, `from` and `to` from the dashboard and the statistics. */
export default async function Page({ searchParams }: { searchParams: Promise<LinkParams> }) {
  const initial = linkFilters.complaints(await searchParams);
  return (
    <RequirePermission permission="COMPLAINTS_MANAGE">
      <AllComplaintsScreen key={JSON.stringify(initial)} initial={initial} />
    </RequirePermission>
  );
}
