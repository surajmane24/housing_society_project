import { RequirePermission } from '@/components/layout/RequirePermission';
import { PeopleListScreen } from '@/components/people/PeopleListScreen';

/** S-5: the people list (AC-6.1). Somebody without PEOPLE_VIEW sees "You do not have access" (AC-3.2). */
export default function PeoplePage() {
  return (
    <RequirePermission permission="PEOPLE_VIEW">
      <PeopleListScreen />
    </RequirePermission>
  );
}
