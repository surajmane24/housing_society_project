import { RequirePermission } from '@/components/layout/RequirePermission';
import { InboxItemScreen } from '@/components/notifications/InboxItemScreen';

/** S-35: one of my notifications (NOTIFICATIONS_OWN). */
export default async function Page({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return (
    <RequirePermission permission="NOTIFICATIONS_OWN">
      <InboxItemScreen id={id} />
    </RequirePermission>
  );
}
