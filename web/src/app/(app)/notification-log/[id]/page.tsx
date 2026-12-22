import { RequirePermission } from '@/components/layout/RequirePermission';
import { NotificationLogItemScreen } from '@/components/notifications/NotificationLogItemScreen';

/** S-39 details: one log entry (NOTIFICATION_LOG_VIEW). */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="NOTIFICATION_LOG_VIEW">
      <NotificationLogItemScreen id={id} />
    </RequirePermission>
  );
}
