import { RequirePermission } from '@/components/layout/RequirePermission';
import { ComplaintStatisticsScreen } from '@/components/reports/ComplaintStatisticsScreen';

/** S-61: complaint statistics (COMPLAINTS_MANAGE). */
export default function Page() {
  return (
    <RequirePermission permission="COMPLAINTS_MANAGE">
      <ComplaintStatisticsScreen />
    </RequirePermission>
  );
}
