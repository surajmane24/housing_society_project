import { RequirePermission } from '@/components/layout/RequirePermission';
import { InboxScreen } from '@/components/notifications/InboxScreen';

export default function Screen() {
  return (
    <RequirePermission permission="NOTIFICATIONS_OWN">
      <InboxScreen />
    </RequirePermission>
  );
}
