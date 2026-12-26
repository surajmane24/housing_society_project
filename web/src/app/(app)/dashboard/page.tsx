import { RequirePermission } from '@/components/layout/RequirePermission';
import { DashboardScreen } from '@/components/reports/DashboardScreen';

/** S-59: the dashboard, for whoever may see at least one of its parts (F-012 US-3). */
export default function Page() {
  return (
    <RequirePermission permission={['DUES_VIEW', 'EXPENSES_VIEW', 'COMPLAINTS_MANAGE']}>
      <DashboardScreen />
    </RequirePermission>
  );
}
