import { ComplaintFormScreen } from '@/components/complaints/ComplaintFormScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** S-56: raise a complaint (COMPLAINTS_OWN). */
export default function Page() {
  return (
    <RequirePermission permission="COMPLAINTS_OWN">
      <ComplaintFormScreen />
    </RequirePermission>
  );
}
