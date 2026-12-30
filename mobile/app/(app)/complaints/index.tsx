import { linkFilters } from '@hsp/shared/links';
import { useLocalSearchParams } from 'expo-router';
import { AllComplaintsScreen } from '@/components/complaints/AllComplaintsScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** `pastTarget=true` comes from the weekly summary (F-009 AC-13.11), `figure` from the dashboard (F-012 AC-12.2). */
export default function Screen() {
  const asked: Partial<Record<'status' | 'assigned' | 'pastTarget', string>> =
    linkFilters.complaints(useLocalSearchParams());
  const { status = '', assigned = '', pastTarget = '' } = asked;
  // category and days are filters of the web only: what nobody can see or change on the phone is not set
  const initial = { status, assigned, pastTarget };
  return (
    <RequirePermission permission="COMPLAINTS_MANAGE">
      <AllComplaintsScreen key={JSON.stringify(initial)} initial={initial} />
    </RequirePermission>
  );
}
