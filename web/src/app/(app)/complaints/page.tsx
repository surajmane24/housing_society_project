import { AllComplaintsScreen } from '@/components/complaints/AllComplaintsScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-58: every complaint of the society (COMPLAINTS_MANAGE). `?pastTarget=true` comes from the weekly summary. */
export default async function Page({ searchParams }: { searchParams: Promise<{ pastTarget?: string }> }) {
  const { pastTarget } = await searchParams;
  return (
    <RequirePermission permission="COMPLAINTS_MANAGE">
      <AllComplaintsScreen pastTarget={pastTarget === 'true'} />
    </RequirePermission>
  );
}
