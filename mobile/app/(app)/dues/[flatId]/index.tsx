import { useLocalSearchParams } from 'expo-router';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { FlatAccountScreen } from '@/components/payments/FlatAccountScreen';

export default function Screen() {
  const { flatId } = useLocalSearchParams<{ flatId: string }>();
  return (
    <RequirePermission permission="DUES_VIEW">
      <FlatAccountScreen flatId={String(flatId)} />
    </RequirePermission>
  );
}
