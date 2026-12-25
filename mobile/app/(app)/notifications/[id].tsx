import { useLocalSearchParams } from 'expo-router';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { InboxItemScreen } from '@/components/notifications/InboxItemScreen';

export default function Screen() {
  const { id, open } = useLocalSearchParams<{ id: string; open?: string }>();
  return (
    <RequirePermission permission="NOTIFICATIONS_OWN">
      <InboxItemScreen id={String(id)} fromPush={open === '1'} />
    </RequirePermission>
  );
}
