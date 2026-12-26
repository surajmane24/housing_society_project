import { RequirePermission } from '@/components/layout/RequirePermission';
import { ReportsScreen } from '@/components/reports/ReportsScreen';

/** The reports, for whoever may open at least one of them (F-012). Web only. */
export default function Page() {
  return (
    <RequirePermission permission={['DUES_VIEW', 'COMPLAINTS_MANAGE']}>
      <ReportsScreen />
    </RequirePermission>
  );
}
