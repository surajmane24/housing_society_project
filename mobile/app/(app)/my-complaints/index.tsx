import { MyComplaintsScreen } from '@/components/complaints/MyComplaintsScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

export default function Screen() {
  return (
    <RequirePermission permission="COMPLAINTS_OWN">
      <MyComplaintsScreen />
    </RequirePermission>
  );
}
