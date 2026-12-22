import { useLocalSearchParams } from 'expo-router';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { InboxItemScreen } from '@/components/notifications/InboxItemScreen';

export default function Screen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return (
    <RequirePermission permission="NOTIFICATIONS_OWN">
      <InboxItemScreen id={String(id)} />
    </RequirePermission>
  );
}
