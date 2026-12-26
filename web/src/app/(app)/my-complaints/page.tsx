import { MyComplaintsScreen } from '@/components/complaints/MyComplaintsScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-55: the complaints the person raised (COMPLAINTS_OWN); the server also asks for a current flat. */
export default function Page() {
  return (
    <RequirePermission permission="COMPLAINTS_OWN">
      <MyComplaintsScreen />
    </RequirePermission>
  );
}
