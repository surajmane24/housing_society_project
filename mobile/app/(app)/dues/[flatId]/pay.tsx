import { useLocalSearchParams } from 'expo-router';
import { RequirePermission } from '@/components/layout/RequirePermission';
import { RecordPaymentScreen } from '@/components/payments/RecordPaymentScreen';

export default function Screen() {
  const { flatId } = useLocalSearchParams<{ flatId: string }>();
  return (
    <RequirePermission permission="PAYMENTS_MANAGE">
      <RecordPaymentScreen flatId={String(flatId)} />
    </RequirePermission>
  );
}
