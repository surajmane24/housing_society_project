import { ComplaintFormScreen } from '@/components/complaints/ComplaintFormScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

export default function Screen() {
  return (
    <RequirePermission permission="COMPLAINTS_OWN">
      <ComplaintFormScreen />
    </RequirePermission>
  );
}
