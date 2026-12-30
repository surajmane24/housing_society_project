import { RequirePermission } from '@/components/layout/RequirePermission';
import { CollectionsReportScreen } from '@/components/reports/CollectionsReportScreen';

/** S-60: collections and expenses of a financial year (DUES_VIEW). */
export default function Page() {
  return (
    <RequirePermission permission="DUES_VIEW">
      <CollectionsReportScreen />
    </RequirePermission>
  );
}
