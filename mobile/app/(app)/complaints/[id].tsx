import { useLocalSearchParams } from 'expo-router';
import { ComplaintScreen } from '@/components/complaints/ComplaintScreen';
import { RequirePermission } from '@/components/layout/RequirePermission';

/** One address for the raiser and for the committee, as on the web: a push and the inbox open it for both. */
export default function Screen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  return (
    <RequirePermission permission={['COMPLAINTS_OWN', 'COMPLAINTS_MANAGE']}>
      <ComplaintScreen key={String(id)} id={String(id)} />
    </RequirePermission>
  );
}
