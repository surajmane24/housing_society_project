import { linkFilters } from '@hsp/shared/links';
import { useLocalSearchParams } from 'expo-router';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { DuesListScreen } from '@/components/payments/DuesListScreen';

/** The address sets the first filters: "Overdue" and its rows on the dashboard (F-012 AC-12.2). */
export default function Screen() {
  const initial = linkFilters.dues(useLocalSearchParams());
  return (
    <RequirePermission permission="DUES_VIEW">
      <DuesListScreen key={JSON.stringify(initial)} initial={initial} />
    </RequirePermission>
  );
}
