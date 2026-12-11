import { RequirePermission } from '@/components/layout/RequirePermission';
import { PeoplePlaceholder } from '@/components/home/PeoplePlaceholder';

/** S-5 is built in slice B (T-17). Until then this page only shows that the permission check works (AC-3.2). */
export default function PeoplePage() {
  return (
    <RequirePermission permission="PEOPLE_VIEW">
      <PeoplePlaceholder />
    </RequirePermission>
  );
}
