import { RequirePermission } from '@/components/layout/RequirePermission';
import { NotificationLogScreen } from '@/components/notifications/NotificationLogScreen';

/** S-39: the notification log (NOTIFICATION_LOG_VIEW: Society Admin, Treasurer). */
export default function Page() {
  return (
    <RequirePermission permission="NOTIFICATION_LOG_VIEW">
      <NotificationLogScreen />
    </RequirePermission>
  );
}
