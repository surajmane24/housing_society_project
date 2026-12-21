import { RequirePermission } from '@/components/layout/RequirePermission';
import { InboxScreen } from '@/components/notifications/InboxScreen';

/** S-34: my notifications (NOTIFICATIONS_OWN). */
export default function Page() {
  return (
    <RequirePermission permission="NOTIFICATIONS_OWN">
      <InboxScreen />
    </RequirePermission>
  );
}
