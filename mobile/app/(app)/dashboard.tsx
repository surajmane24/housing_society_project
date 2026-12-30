import { RequirePermission } from '@/components/layout/RequirePermission';
import { DashboardScreen } from '@/components/reports/DashboardScreen';

/** S-59: for whoever may see at least one of its parts (F-012 AC-12.1). */
export default function Screen() {
  return (
    <RequirePermission permission={['DUES_VIEW', 'EXPENSES_VIEW', 'COMPLAINTS_MANAGE']}>
      <DashboardScreen />
    </RequirePermission>
  );
}
